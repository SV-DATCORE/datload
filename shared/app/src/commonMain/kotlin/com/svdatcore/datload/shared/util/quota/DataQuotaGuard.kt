package com.svdatcore.datload.shared.util.quota

import com.svdatcore.core.downloader.DownloadManagerEvents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/** Stops the downloads when the quota is reached, then starts them again with the next period. */
class DataQuotaGuard(
    private val quota: MutableStateFlow<DataQuota>,
    private val downloads: QuotaDownloads,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val counter = ReceivedBytesCounter()
    private var notSavedBytes = 0L
    private var checksBeforeSave = CHECKS_BETWEEN_SAVES
    private var job: Job? = null

    private val _stopped = MutableSharedFlow<DataQuota>(extraBufferCapacity = 8)

    /** each time that downloads are stopped by the quota */
    val stopped = _stopped.asSharedFlow()

    /** the downloads must be ready */
    @Synchronized
    fun boot() {
        if (job != null) return
        job = scope.launch {
            quota.map { it.isEnabled }.distinctUntilChanged().collectLatest { isEnabled ->
                if (isEnabled) watch() else release()
            }
        }
    }

    private suspend fun watch() = coroutineScope {
        // what was received without the quota does not count
        counter.forget()
        launch { downloads.events.collect(::onEvent) }
        while (true) {
            check()
            delay(CHECK_INTERVAL)
        }
    }

    private fun onEvent(event: DownloadManagerEvents) {
        val item = event.downloadItem
        when (event) {
            is DownloadManagerEvents.OnJobAdded -> counter.onStarting(item.id, size = 0)
            is DownloadManagerEvents.OnJobCompleted -> counter.onCompleted(item.id, event.receivedSize)
            is DownloadManagerEvents.OnJobRemoved -> counter.onRemoved(item.id)
            else -> Unit
        }
    }

    internal suspend fun check() {
        counter.onSizes(downloads.sizes())
        val newBytes = counter.take()
        notSavedBytes += newBytes
        val isReached = quota.value.receive(notSavedBytes, now()).isReached(now())
        checksBeforeSave--
        // the file of the settings is not written again every second
        if (notSavedBytes > 0 && (isReached || newBytes == 0L || checksBeforeSave <= 0)) save()
        if (isReached) hold() else release()
    }

    private fun save() {
        val received = notSavedBytes
        quota.update { it.receive(received, now()) }
        notSavedBytes = 0
        checksBeforeSave = CHECKS_BETWEEN_SAVES
    }

    /** It is asked again at each check: a download started by the user or by a queue has to wait too. */
    private suspend fun hold() {
        val stoppedNow = downloads.stopActive()
        if (stoppedNow.isEmpty) return
        quota.update { it.copy(held = it.held + stoppedNow) }
        _stopped.tryEmit(quota.value)
    }

    private suspend fun release() {
        val held = quota.value.held
        if (held.isEmpty) return
        quota.update { it.copy(held = HeldDownloads()) }
        downloads.resume(held)
    }

    private companion object {
        val CHECK_INTERVAL = 1.seconds
        const val CHECKS_BETWEEN_SAVES = 10
    }
}
