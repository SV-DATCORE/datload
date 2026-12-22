package com.svdatcore.datload.shared.torrent.download

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.downloader.destination.DownloadDestination
import com.svdatcore.core.downloader.downloaditem.DownloadJob
import com.svdatcore.core.downloader.downloaditem.DownloadJobExtraConfig
import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.core.downloader.exception.DownloadValidationException
import com.svdatcore.core.downloader.exception.TooManyErrorException
import com.svdatcore.core.downloader.utils.printStackIfNOtUsual
import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import com.svdatcore.datload.shared.torrent.engine.TorrentProgress
import com.svdatcore.datload.shared.torrent.engine.TorrentTransfer
import com.svdatcore.datload.shared.torrent.metadata.Torrent
import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadata
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Follows the engine for one torrent: finds what it contains, gives it a free name, starts it again after an error.
 */
class TorrentDownloadJob(
    override val downloadItem: TorrentDownloadItem,
    downloadManager: DownloadManager,
    private val tools: TorrentJobTools,
) : DownloadJob(downloadManager) {
    private lateinit var destination: TorrentDownloadDestination
    private val workFolder = TorrentWorkFolder.of(downloadManager, downloadItem.id)
    private val itemSpeedLimit = MutableStateFlow(downloadItem.speedLimit)
    private val _peers = MutableStateFlow(0)

    /**
     * how many people are sending or receiving this torrent with us
     */
    val peers = _peers.asStateFlow()

    @Volatile
    private var metadata: TorrentMetadata? = null

    @Volatile
    private var receivedBytes = 0L

    /**
     * every file is there, the download only has to be registered
     */
    @Volatile
    private var isFinishing = false

    /**
     * nobody has the torrent for now: other downloads can start in the meantime
     */
    @Volatile
    private var isWaitingForPeers = false
    private var lastSavedItem: TorrentDownloadItem? = null

    override fun getDestination(): DownloadDestination = destination
    override fun getDownloadedSize(): Long = receivedBytes

    override suspend fun actualBoot() {
        withContext(Dispatchers.IO) {
            metadata = workFolder.readMetadata()
            // keep what the window has just found: a .torrent file may be gone tomorrow
            if (metadata == null) contentAtHand()?.let(::remember)
        }
        initializeDestination()
        measureReceivedBytes()
    }

    /**
     * @return null when it has to be searched on the network, or when the file can't be read: resuming will say why
     */
    private suspend fun contentAtHand(): Torrent? {
        tools.source.take(downloadItem.link)?.let { return it }
        if (TorrentLink.parse(downloadItem.link) !is TorrentLink.LocalFile) return null
        return try {
            tools.source.load(downloadItem.link)
        } catch (e: TorrentException) {
            e.printStackIfNOtUsual()
            null
        }
    }

    override fun initializeDestination() {
        destination = TorrentDownloadDestination(
            outputFile = downloadManager.calculateOutputFile(downloadItem),
            workFolder = workFolder,
            isOutputOurs = downloadItem.startTime != null,
            metadata = metadata,
        )
    }

    /**
     * returns once the first pieces arrive, or after a while: looking for people who have the torrent can be long
     */
    override suspend fun resume() {
        if (!_isDownloadActive.compareAndSet(expect = false, update = true)) return
        isFinishing = false
        isWaitingForPeers = false
        val started = CompletableDeferred<Unit>()
        val activeScope = newScopeBasedOn(scope).also { activeDownloadScope = it }
        activeScope.launch(Dispatchers.IO) { downloadWithRetries(onStarted = { started.complete(Unit) }) }
            .invokeOnCompletion { started.complete(Unit) }
        withTimeoutOrNull(START_TIMEOUT) { started.await() }
    }

    private suspend fun downloadWithRetries(onStarted: () -> Unit) {
        boot()
        var failures = 0
        while (true) {
            onDownloadResuming(isFirstAttempt = failures == 0)
            val bytesBefore = receivedBytes
            var isContentKnown = false
            try {
                val torrent = findTorrent()
                isContentKnown = true
                prepare(torrent.metadata)
                transfer(torrent, onStarted)
                isFinishing = true
                return onDownloadFinished()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackIfNOtUsual()
                val canWait = isContentKnown && e is TorrentException && e.failure == TorrentFailure.NO_PEERS
                val isWaitOver = isWaitingForPeers && !canWait
                if (isWaitOver) isWaitingForPeers = false
                failures = if (receivedBytes > bytesBefore || isWaitOver) 1 else failures + 1
                if (!canRetry(e, failures) && !(canWait && waitForPeers())) return stopBecauseOf(e)
            }
            val wait = delayAfter(failures)
            _status.value = DownloadJobStatus.Retrying(wait.inWholeMilliseconds)
            delay(wait)
        }
    }

    /**
     * the person who has the torrent may come back tomorrow: asking less and less often is enough
     */
    private fun delayAfter(failures: Int): Duration {
        val extraFailures = (failures - downloadManager.settings.maxDownloadRetryCount).coerceIn(0, MAX_DOUBLINGS)
        return (tools.retryDelay * (1 shl extraFailures)).coerceAtMost(LONGEST_DELAY)
    }

    /**
     * Leaves the place of this torrent to the next download of its queue.
     *
     * @return false when it can't: a queue does not start the files of a website any more once three of them wait, and
     * the .torrent file may come from there
     */
    private fun waitForPeers(): Boolean {
        if (isWaitingForPeers) return true
        synchronized(tools) {
            val others = downloadManager.downloadJobs.count {
                it is TorrentDownloadJob && it.isWaitingForPeers && downloadManager.haveSameServer(id, it.id)
            }
            if (others >= MAX_WAITING_FROM_SAME_WEBSITE) return false
            isWaitingForPeers = true
        }
        onDownloadWaiting()
        return true
    }

    /**
     * a download added without opening the window, by the API for example, does not know its content yet
     */
    private suspend fun findTorrent(): Torrent {
        workFolder.readContent()?.let { content ->
            runCatching { tools.engine.read(content) }
                .onSuccess {
                    // the names may not be chosen as they were by the version that saved them
                    if (it.metadata != metadata) remember(it)
                    return it
                }
                .onFailure { if (it is CancellationException) throw it }
        }
        return tools.source.load(downloadItem.link, downloadItem.headers).also(::remember)
    }

    private fun remember(torrent: Torrent) {
        workFolder.save(torrent.content, torrent.metadata)
        metadata = torrent.metadata
    }

    /**
     * Everything that must be true before the engine writes the first byte: from then on the output is ours.
     */
    private suspend fun prepare(metadata: TorrentMetadata) {
        val size = metadata.sizeOf(downloadItem.selectedFiles)
        tools.requirements.check(downloadItem, size - receivedBytes)
        if (downloadItem.startTime == null) {
            val placeholder = TorrentName.placeholder(downloadItem.requireTorrentLink())
            val wantedName = if (downloadItem.name == placeholder) metadata.name else downloadItem.name
            tools.naming.claim(this, wantedName) { name ->
                downloadItem.name = name
                downloadItem.startTime = System.currentTimeMillis()
            }
        }
        downloadItem.contentLength = size
        downloadItem.status = DownloadStatus.Downloading
        initializeDestination()
        saveState().getOrThrow()
        downloadManager.onDownloadItemChange(downloadItem)
    }

    private suspend fun transfer(torrent: Torrent, onStarted: () -> Unit) {
        val transfer = TorrentTransfer(
            torrent = torrent,
            output = destination.outputFile,
            magnet = (downloadItem.requireTorrentLink() as? TorrentLink.Magnet)?.uri,
            selection = downloadItem.selectedFiles,
            resumeFile = workFolder.resumeFile,
            speedLimit = itemSpeedLimit,
        )
        var lastSave = TimeSource.Monotonic.markNow()
        try {
            tools.engine.download(transfer).collect { progress ->
                onProgress(progress)
                if (progress.receivedBytes > 0 || progress.peers > 0) onStarted()
                if (lastSave.elapsedNow() > SAVE_INTERVAL) {
                    saveReceivedBytes()
                    lastSave = TimeSource.Monotonic.markNow()
                }
            }
        } finally {
            saveReceivedBytes()
            _peers.value = 0
        }
    }

    private fun saveReceivedBytes() {
        try {
            workFolder.saveReceivedBytes(receivedBytes)
        } catch (e: IOException) {
            // it is only shown to the user, the engine knows what it has
            e.printStackTrace()
        }
    }

    private fun onProgress(progress: TorrentProgress) {
        _peers.value = progress.peers
        if (progress.isChecking) {
            _status.value = DownloadJobStatus.PreparingFile(progress.percent)
            return
        }
        receivedBytes = sizeOnDisk(progress)
        if (isWaitingForPeers && progress.peers == 0) {
            // it only takes its place back when somebody is there
            _status.value = DownloadJobStatus.Resuming
            return
        }
        isWaitingForPeers = false
        if (status.value != DownloadJobStatus.Downloading) onDownloadResumed()
    }

    /**
     * the engine counts whole pieces, the user sees the size of the chosen files
     */
    private fun sizeOnDisk(progress: TorrentProgress): Long {
        val size = downloadItem.contentLength
        return when {
            progress.wantedBytes <= 0 -> 0
            progress.wantedBytes == size -> progress.receivedBytes
            else -> (progress.receivedBytes.toDouble() / progress.wantedBytes * size).toLong()
        }.coerceIn(0, size.coerceAtLeast(0))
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

    override suspend fun pause(throwable: Throwable) {
        boot()
        // the engine saves what it has received before this returns
        activeDownloadScope?.coroutineContext?.job?.cancelAndJoin()
        activeDownloadScope = null
        isWaitingForPeers = false
        if (isFinishing && throwable is CancellationException) {
            // too late to stop anything
            isDownloadActive.first { !it }
            return
        }
        onDownloadCanceled(throwable)
    }

    override suspend fun reset() {
        pause()
        val isTorrentOfLink = withContext(Dispatchers.IO) {
            destination.deleteOutputFile()
            workFolder.forgetProgress()
            workFolder.hasContent
        }
        receivedBytes = 0
        downloadItem.status = DownloadStatus.Added
        downloadItem.startTime = null
        downloadItem.completeTime = null
        if (!isTorrentOfLink) forgetTorrent(isNameOfTorrent = hasNameOfTorrent(downloadItem))
        initializeDestination()
        saveState()
        downloadManager.onDownloadItemChange(downloadItem)
    }

    override fun onDownloadFinishedBeforeSave() {
        receivedBytes = downloadItem.contentLength
    }

    override suspend fun changeConfig(
        updater: (IDownloadItem) -> Unit,
        extraConfig: DownloadJobExtraConfig?,
    ): IDownloadItem {
        boot()
        val previous = downloadItem.copy()
        val updated = previous.copy().apply(updater)
        val change = TorrentChange(previous, updated, downloadManager)
        val mustRestart = change.needsRestart && isDownloadActive.value
        if (mustRestart) pause()
        val isFinished = downloadItem.status == DownloadStatus.Completed
        val mustForget = change.isAnotherTorrent && !isFinished
        if (mustForget) {
            // before anything is moved: those files have nothing to do in the new folder
            withContext(Dispatchers.IO) { destination.deleteOutputFile() }
        } else if (change.isMoved) {
            withContext(Dispatchers.IO) { destination.moveOutput(downloadManager.calculateOutputFile(updated)) }
        }
        // pausing has just changed the status
        downloadItem.applyFrom(updated.copy(status = downloadItem.status, startTime = downloadItem.startTime))
        if (mustForget) forgetTorrent(isNameOfTorrent = previous.name == updated.name && hasNameOfTorrent(previous))
        // the finished files stay, but starting again must give the ones of the new link
        if (change.isAnotherTorrent && isFinished) withContext(Dispatchers.IO) { workFolder.forgetContent() }
        if (change.isSelectionChanged) {
            metadata?.let { downloadItem.contentLength = it.sizeOf(downloadItem.selectedFiles) }
        }
        initializeDestination()
        itemSpeedLimit.value = downloadItem.speedLimit
        extraConfig?.let { extraConfigsReceived(it) }
        saveState()
        if (mustRestart) scope.launch { resume() }
        return downloadItem
    }

    /**
     * the link now leads to other files: what is known about the first ones is of no use
     *
     * @param isNameOfTorrent the user has not chosen the name, so the one of the next torrent replaces it
     */
    private suspend fun forgetTorrent(isNameOfTorrent: Boolean) = withContext(Dispatchers.IO) {
        workFolder.delete()
        metadata = null
        contentAtHand()?.let(::remember)
        receivedBytes = 0
        if (isNameOfTorrent) downloadItem.name = TorrentName.placeholder(downloadItem.requireTorrentLink())
        downloadItem.startTime = null
        downloadItem.contentLength = metadata?.sizeOf(downloadItem.selectedFiles) ?: IDownloadItem.LENGTH_UNKNOWN
    }

    private fun hasNameOfTorrent(item: TorrentDownloadItem): Boolean {
        return item.name == metadata?.name || item.name == TorrentName.placeholder(item.requireTorrentLink())
    }

    private suspend fun measureReceivedBytes() {
        receivedBytes = if (downloadItem.status == DownloadStatus.Completed) {
            downloadItem.contentLength.coerceAtLeast(0)
        } else {
            withContext(Dispatchers.IO) { workFolder.readReceivedBytes() }
        }
    }

    override suspend fun actualSaveState() {
        if (lastSavedItem == downloadItem) return
        downloadManager.dlListDb.update(downloadItem)
        lastSavedItem = downloadItem.copy()
    }

    override suspend fun actualRestoreState() = measureReceivedBytes()

    // the connection count and the part size mean nothing to a torrent
    override fun reloadSettings() = Unit

    override suspend fun extraConfigsReceived(config: DownloadJobExtraConfig) = Unit

    private companion object {
        val START_TIMEOUT = 10.seconds
        val SAVE_INTERVAL = 10.seconds
        val LONGEST_DELAY = 5.minutes
        const val MAX_DOUBLINGS = 10
        const val MAX_WAITING_FROM_SAME_WEBSITE = 2
    }
}
