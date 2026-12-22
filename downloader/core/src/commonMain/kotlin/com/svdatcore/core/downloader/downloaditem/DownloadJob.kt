package com.svdatcore.core.downloader.downloaditem

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.downloader.destination.DownloadDestination
import com.svdatcore.core.downloader.downloaditem.contexts.ResumingInfo
import com.svdatcore.core.downloader.exception.DownloadDiscardedException
import com.svdatcore.core.downloader.exception.DownloadIsInUnstableStateException
import com.svdatcore.core.downloader.utils.ExceptionUtils
import com.svdatcore.core.downloader.utils.throwIfCancelled
import com.svdatcore.core.util.suspendGuardedEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

abstract class DownloadJob(
    val downloadManager: DownloadManager,
) {
    protected val _isDownloadActive = MutableStateFlow(false)
    val isDownloadActive = _isDownloadActive.asStateFlow()

    abstract val downloadItem: IDownloadItem
    val id get() = downloadItem.id
    val scope = CoroutineScope(SupervisorJob())
    var activeDownloadScope: CoroutineScope? = null
    abstract fun getDestination(): DownloadDestination
    private val booted = suspendGuardedEntry()

    protected val _status = MutableStateFlow<DownloadJobStatus>(DownloadJobStatus.IDLE)
    val status = _status.asStateFlow()

    suspend fun boot() {
        booted.action {
            actualBoot()
        }
    }

    abstract suspend fun actualBoot()
    abstract fun initializeDestination()
    abstract suspend fun reset()
    abstract suspend fun resume()
    abstract suspend fun pause(throwable: Throwable = CancellationException())

    // these are non-thread safe
    // thread safety handled by [save/restore]State
    abstract suspend fun actualSaveState()
    abstract suspend fun actualRestoreState()

    val saveLock = Mutex()
    suspend fun saveState(): Result<Unit> {
        return runCatching {
            saveLock.withLock {
                actualSaveState()
            }
        }.throwIfCancelled()
    }
    /**
     * restore to a stable state, at a position that we are sure the download is saved properly
     */
    suspend fun restoreState() {
        saveLock.withLock {
            actualRestoreState()
        }
    }

    protected fun ensureBooted() {
        require(booted.isDone()) {
            "DownloadJob is not booted! Call boot() before using this object."
        }
    }

    protected fun startAutoSaver() {
        activeDownloadScope?.launch(Dispatchers.IO) {
            while (true) {
                val duration = measureTime {
                    saveState().onFailure {
                        scope.launch {
                            pause(DownloadIsInUnstableStateException(it))
                        }
                        break
                    }
                }
                // a slow disk must spend its time on the download rather than on its state
                delay((duration * 4).coerceIn(1.seconds, 10.seconds))
            }
        }
    }

    /**
     * [isFirstAttempt]: is this the first resume attempt or its after retry
     */
    protected fun onDownloadResuming(
        isFirstAttempt: Boolean,
    ) {
        if (isFirstAttempt) {
            // the link may have been changed since the wait
            hasWaitedForOtherDownloads = false
        }
        _status.update {
            DownloadJobStatus.Resuming
        }
        downloadManager.onDownloadResuming(
            downloadItem,
            ResumingInfo(
                isFirstAttempt = isFirstAttempt
            )
        )
    }

    /**
     * The first error of a new link is shown at once, the link may be wrong.
     * But when the network is down, the downloads must wait for it: otherwise a whole queue fails in a few seconds.
     */
    protected fun shouldStopAtFirstError(e: Throwable): Boolean = when {
        ExceptionUtils.isNetworkError(e) || ExceptionUtils.isServerBusy(e) ->
            !hasLinkWorkedBefore() && !hasWaitedForOtherDownloads && !downloadManager.isResumedByQueue(id)

        ExceptionUtils.isResponseError(e) -> true
        else -> false
    }

    /**
     * The other downloads already use all the connections that the server allows. It is not a failure of this one: it
     * gets its place when they end, however long it takes.
     */
    protected fun mustWaitForOtherDownloads(e: Throwable): Boolean =
        ExceptionUtils.isServerBusy(e) && downloadManager.isAnotherDownloadUsingServerOf(downloadItem)

    // after such a wait, the server may need a moment to notice that the other downloads are over
    @Volatile
    protected var hasWaitedForOtherDownloads = false
        private set

    protected fun onDownloadWaiting() {
        hasWaitedForOtherDownloads = true
        downloadManager.onDownloadWaiting(downloadItem)
    }

    /** True when the server gives nothing to this download: it is not the reason why the other ones are refused. */
    open fun isRefusedByBusyServer(): Boolean = false

    protected open fun hasLinkWorkedBefore(): Boolean = getDownloadedSize() > 0

    protected fun onDownloadResumed() {
        _status.update { DownloadJobStatus.Downloading }
        downloadManager.onDownloadResumed(downloadItem)
    }

    protected suspend fun onDownloadCanceled(throwable: Throwable) {
        if (ExceptionUtils.isNormalCancellation(throwable) && ending.get() != Ending.NONE) {
            if (throwable is DownloadDiscardedException) {
                ending.compareAndSet(Ending.RUNNING, Ending.GIVEN_UP)
            }
            // everything is received, there is nothing left to stop. A file still being written can't be deleted either.
            isDownloadActive.first { !it }
            return
        }
        _status.update { DownloadJobStatus.Canceled(throwable) }
        if (ExceptionUtils.isNormalCancellation(throwable)) {
            downloadItem.status = DownloadStatus.Paused
        } else {
            downloadItem.status = DownloadStatus.Error
        }
        _isDownloadActive.update { false }
        if (ExceptionUtils.isDownloadRestoreStateRequired(throwable)) {
            restoreState()
        } else {
            saveState()
        }
        downloadManager.onDownloadCanceled(downloadItem, throwable)
    }

    private enum class Ending {
        NONE,

        /** the file is being completed, from the received parts */
        RUNNING,

        /** nobody wants the file anymore */
        GIVEN_UP,
    }

    private val ending = AtomicReference(Ending.NONE)

    /**
     * When the last parts end at the same time, each of them calls this function.
     * Only the first call counts: finishing again would rewrite a file which is already completed.
     */
    protected fun onDownloadFinished() {
        if (!ending.compareAndSet(Ending.NONE, Ending.RUNNING)) {
            return
        }
        scope.launch {
            try {
                getDestination().onAllPartsCompleted {
                    if (ending.get() == Ending.GIVEN_UP) throw DownloadDiscardedException()
                    _status.value = DownloadJobStatus.PreparingFile(it)
                }
            } catch (e: Exception) {
                // the user can resume the download to try again
                ending.set(Ending.NONE)
                pause(e)
                return@launch
            }
            getDestination().getOutputFiles().forEach(downloadManager.finishFile)
            downloadItem.status = DownloadStatus.Completed
            downloadItem.completeTime = System.currentTimeMillis()
            onDownloadFinishedBeforeSave()
            // before the end is visible: the application may be waiting for it to close
            saveState()
            _status.value = DownloadJobStatus.Finished
            _isDownloadActive.update { false }
            downloadManager.onDownloadFinished(downloadItem, getReceivedSize())
        }
    }

    open fun onDownloadFinishedBeforeSave() {}
    abstract fun getDownloadedSize(): Long

    /** What came from the network: the size of the file itself changes when the app converts it. */
    open fun getReceivedSize(): Long = getDownloadedSize()

    fun downloadRemoved(
        removeOutputFile: Boolean = true,
    ) {
        ensureBooted()
        getDestination().cleanUpJunkFiles()
        if (removeOutputFile) {
            getDestination().deleteOutputFile()
        }
    }

    abstract fun reloadSettings()

    fun newScopeBasedOn(scope: CoroutineScope): CoroutineScope {
        return CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext.job))
    }

    fun close() {
        scope.cancel()
    }

    abstract suspend fun changeConfig(
        updater: (IDownloadItem) -> Unit,
        extraConfig: DownloadJobExtraConfig?
    ): IDownloadItem

    abstract suspend fun extraConfigsReceived(config: DownloadJobExtraConfig)
}
