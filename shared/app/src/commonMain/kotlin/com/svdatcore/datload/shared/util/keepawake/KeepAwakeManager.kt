package com.svdatcore.datload.shared.util.keepawake

import com.svdatcore.datload.shared.util.DownloadSystem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.transformLatest
import kotlin.time.Duration.Companion.seconds

class KeepAwakeManager(
    private val keepAwake: KeepAwake,
    private val downloadSystem: DownloadSystem,
    private val scope: CoroutineScope,
) {
    var job: Job? = null

    fun boot() {
        enable()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Synchronized
    fun enable() {
        job?.cancel()
        job = downloadSystem.downloadMonitor
            .activeDownloadCount
            .map { it > 0 }
            .distinctUntilChanged()
            .transformLatest { isDownloadsActive ->
                // a phone which falls asleep between two files would not start the next one
                if (!isDownloadsActive) delay(ALLOW_SLEEP_AFTER)
                emit(isDownloadsActive)
            }
            .distinctUntilChanged()
            .onEach { isDownloadsActive ->
                if (isDownloadsActive) {
                    keepAwake.keepAwake()
                } else {
                    keepAwake.allowSleep()
                }
            }.launchIn(scope)
    }

    @Synchronized
    fun disable() {
        job?.cancel()
    }

    private companion object {
        val ALLOW_SLEEP_AFTER = 10.seconds
    }
}
