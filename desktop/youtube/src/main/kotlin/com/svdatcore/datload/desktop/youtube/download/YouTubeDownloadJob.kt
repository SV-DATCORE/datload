package com.svdatcore.datload.desktop.youtube.download

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.downloader.destination.DownloadDestination
import com.svdatcore.core.downloader.downloaditem.DownloadJob
import com.svdatcore.core.downloader.downloaditem.DownloadJobExtraConfig
import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.core.downloader.exception.DownloadValidationException
import com.svdatcore.core.downloader.exception.TooManyErrorException
import com.svdatcore.core.downloader.utils.FileNameUtil
import com.svdatcore.core.downloader.utils.printStackIfNOtUsual
import com.svdatcore.datload.desktop.youtube.format.YouTubeFileName
import com.svdatcore.datload.desktop.youtube.link.YouTubeLink
import com.svdatcore.datload.desktop.youtube.ytdlp.YouTubeDownloadEvent
import com.svdatcore.datload.desktop.youtube.ytdlp.YouTubeEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.time.Duration

/**
 * Runs yt-dlp for one video: follows its progress, starts it again after a network error and delivers the file.
 */
class YouTubeDownloadJob(
    override val downloadItem: YouTubeDownloadItem,
    downloadManager: DownloadManager,
    private val engine: YouTubeEngine,
    private val speedLimits: SpeedLimits,
    private val retryDelay: Duration,
    private val delivery: FileDelivery,
    private val naming: Mutex,
) : DownloadJob(downloadManager) {
    private lateinit var destination: YouTubeDownloadDestination
    private val itemSpeedLimit = MutableStateFlow(downloadItem.speedLimit)

    @Volatile
    private var receivedBytes = 0L

    /** null until the file is finished: joining the picture and the sound, or converting them, gives another size */
    @Volatile
    private var finishedSize: Long? = null

    @Volatile
    private var isConverting = false

    /**
     * the file has arrived, it only has to be registered
     */
    @Volatile
    private var isFinishing = false
    private var lastSavedItem: YouTubeDownloadItem? = null

    override fun getDestination(): DownloadDestination = destination
    override fun getDownloadedSize(): Long = finishedSize ?: receivedBytes
    override fun getReceivedSize(): Long = receivedBytes

    override suspend fun actualBoot() {
        initializeDestination()
        measureReceivedBytes()
    }

    override fun initializeDestination() {
        destination = YouTubeDownloadDestination(
            outputFile = downloadManager.calculateOutputFile(downloadItem),
            workFolder = downloadManager.downloadDataFolder.resolve(id.toString()),
            delivery = delivery,
            isOutputOurs = downloadItem.status == DownloadStatus.Completed,
        )
    }

    /**
     * returns once the first bytes arrive, or when the download can't start
     */
    override suspend fun resume() {
        if (!_isDownloadActive.compareAndSet(expect = false, update = true)) return
        isFinishing = false
        val started = CompletableDeferred<Unit>()
        val activeScope = newScopeBasedOn(scope).also { activeDownloadScope = it }
        activeScope.launch {
            // kept between two attempts: giving its share of the speed back would restart all the other downloads
            speedLimits.share { downloadWithRetries(onStarted = { started.complete(Unit) }) }
        }.invokeOnCompletion { started.complete(Unit) }
        started.await()
    }

    private suspend fun downloadWithRetries(onStarted: () -> Unit) {
        boot()
        var failures = 0
        while (true) {
            onDownloadResuming(isFirstAttempt = failures == 0)
            val bytesBefore = receivedBytes
            try {
                nameAfterTitle()
                return finish(transfer(onStarted))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackIfNOtUsual()
                failures = if (receivedBytes > bytesBefore) 1 else failures + 1
                if (!canRetry(e, failures)) return stopBecauseOf(e)
            }
            _status.value = DownloadJobStatus.Retrying(retryDelay.inWholeMilliseconds)
            delay(retryDelay)
            engine.forget(currentLink())
        }
    }

    /**
     * The file is delivered here, where pausing can still stop it. Failing to write it is not a reason to download again.
     */
    private suspend fun finish(media: File) {
        _status.value = DownloadJobStatus.PreparingFile(null)
        try {
            takeFreeName()
            destination.deliver(media)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            scope.launch { pause(e) }
            return
        }
        isFinishing = true
        onDownloadFinished()
    }

    /**
     * a download added without opening the window, by the API for example, does not know its title yet
     */
    private suspend fun nameAfterTitle() {
        val link = currentLink()
        if (downloadItem.name != YouTubeFileName.placeholder(link.videoId, downloadItem.format)) return
        val name = YouTubeFileName.create(engine.fetchInfo(link).title, downloadItem.format)
        naming.withLock {
            val file = downloadManager.calculateOutputFile(downloadItem.copy(name = name))
            if (!file.exists() && !belongsToAnotherDownload(file)) rename(name)
        }
    }

    /**
     * the name was free when the download was added, something else may have taken it since
     */
    private suspend fun takeFreeName() {
        if (destination.isOutputOurs) return
        naming.withLock {
            val name = FileNameUtil.numberedIfExists(downloadManager.calculateOutputFile(downloadItem))
                .first { !belongsToAnotherDownload(it) }
                .name
            if (name != downloadItem.name) rename(name)
        }
    }

    private suspend fun rename(name: String) {
        downloadItem.name = name
        initializeDestination()
        saveState()
        downloadManager.onDownloadItemChange(downloadItem)
    }

    private suspend fun belongsToAnotherDownload(file: File): Boolean {
        return downloadManager.dlListDb.getAll().any {
            it.id != id && downloadManager.calculateOutputFile(it) == file
        }
    }

    private fun canRetry(error: Exception, failures: Int): Boolean {
        return !isCritical(error) && failures <= downloadManager.settings.maxDownloadRetryCount
    }

    private fun isCritical(error: Exception) = error is DownloadValidationException && error.isCritical()

    private fun stopBecauseOf(error: Exception) {
        val reason = if (isCritical(error)) error else TooManyErrorException(error)
        // pausing cancels the active scope, where this is running
        scope.launch { pause(reason) }
    }

    /**
     * yt-dlp only reads its speed limit when it starts, so it is started again when the limit changes.
     * It continues with the files it finds in the work folder.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun transfer(onStarted: () -> Unit): File {
        isConverting = false
        return speedLimits.limitFor(itemSpeedLimit)
            .filter { !isConverting }
            .transformLatest { limit -> emit(transferWithLimit(limit, onStarted)) }
            .first()
    }

    private suspend fun transferWithLimit(limit: Long, onStarted: () -> Unit): File {
        var media: File? = null
        engine.download(currentLink(), downloadItem.format, destination.workFolder, limit).collect { event ->
            when (event) {
                is YouTubeDownloadEvent.Transferring -> {
                    onTransferring(event)
                    onStarted()
                }

                YouTubeDownloadEvent.Converting -> {
                    isConverting = true
                    _status.value = DownloadJobStatus.PreparingFile(null)
                    onStarted()
                }

                is YouTubeDownloadEvent.Finished -> media = event.file
            }
        }
        return checkNotNull(media) { "The download ended without any file" }
    }

    private suspend fun onTransferring(event: YouTubeDownloadEvent.Transferring) {
        receivedBytes = event.downloadedBytes
        val isStarting = status.value != DownloadJobStatus.Downloading
        val total = event.totalBytes ?: downloadItem.contentLength
        if (!isStarting && total == downloadItem.contentLength) return
        downloadItem.contentLength = total
        downloadItem.status = DownloadStatus.Downloading
        downloadItem.startTime = downloadItem.startTime ?: System.currentTimeMillis()
        saveState()
        if (isStarting) onDownloadResumed()
    }

    private fun currentLink(): YouTubeLink = downloadItem.requireYouTubeLink()

    override suspend fun pause(throwable: Throwable) {
        boot()
        activeDownloadScope?.coroutineContext?.job?.cancelAndJoin()
        activeDownloadScope = null
        if (isFinishing && throwable is CancellationException) {
            // too late to stop anything
            isDownloadActive.first { !it }
            return
        }
        onDownloadCanceled(throwable)
    }

    override suspend fun reset() {
        pause()
        clearWorkFolder()
        engine.forget(currentLink())
        downloadItem.contentLength = IDownloadItem.LENGTH_UNKNOWN
        downloadItem.status = DownloadStatus.Added
        downloadItem.startTime = null
        downloadItem.completeTime = null
        saveState()
        downloadManager.onDownloadItemChange(downloadItem)
    }

    override fun onDownloadFinishedBeforeSave() {
        val size = destination.outputFile.length()
        downloadItem.contentLength = size
        finishedSize = size
    }

    override suspend fun changeConfig(
        updater: (IDownloadItem) -> Unit,
        extraConfig: DownloadJobExtraConfig?,
    ): IDownloadItem {
        boot()
        val previous = downloadItem.copy()
        val updated = previous.copy().apply(updater)
        val isSourceChanged = updated.link != previous.link || updated.format != previous.format
        val isMoved = downloadManager.calculateOutputFile(updated) != downloadManager.calculateOutputFile(previous)
        val mustRestart = (isSourceChanged || isMoved) && isDownloadActive.value
        if (mustRestart) pause()
        if (isMoved && previous.status == DownloadStatus.Completed) {
            destination.moveOutput(downloadManager.calculateOutputFile(updated))
        }
        // pausing has just changed the status
        downloadItem.applyFrom(updated.copy(status = downloadItem.status))
        if (isMoved) initializeDestination()
        if (isSourceChanged && downloadItem.status != DownloadStatus.Completed) {
            clearWorkFolder()
            downloadItem.contentLength = IDownloadItem.LENGTH_UNKNOWN
        }
        itemSpeedLimit.value = downloadItem.speedLimit
        extraConfig?.let { extraConfigsReceived(it) }
        saveState()
        if (mustRestart) scope.launch { resume() }
        return downloadItem
    }

    private suspend fun clearWorkFolder() {
        withContext(Dispatchers.IO) { destination.cleanUpJunkFiles() }
        receivedBytes = 0
        finishedSize = null
    }

    private suspend fun measureReceivedBytes() {
        receivedBytes = if (downloadItem.status == DownloadStatus.Completed) {
            downloadItem.contentLength.coerceAtLeast(0)
        } else {
            withContext(Dispatchers.IO) { destination.receivedBytes() }
        }
    }

    override suspend fun actualSaveState() {
        if (lastSavedItem == downloadItem) return
        downloadManager.dlListDb.update(downloadItem)
        lastSavedItem = downloadItem.copy()
    }

    override suspend fun actualRestoreState() = measureReceivedBytes()

    // the connection count and the part size mean nothing to yt-dlp
    override fun reloadSettings() = Unit

    override suspend fun extraConfigsReceived(config: DownloadJobExtraConfig) = Unit
}
