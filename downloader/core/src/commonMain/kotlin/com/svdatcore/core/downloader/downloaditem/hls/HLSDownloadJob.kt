package com.svdatcore.core.downloader.downloaditem.hls

import io.lindstrom.m3u8.model.MediaPlaylist
import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.core.downloader.destination.DownloadDestination
import com.svdatcore.core.downloader.destination.SegmentedDownloadDestination
import com.svdatcore.core.downloader.downloaditem.DownloadJob
import com.svdatcore.core.downloader.downloaditem.DownloadJobExtraConfig
import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.RetryDelays
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.core.downloader.exception.DownloadDiscardedException
import com.svdatcore.core.downloader.exception.DownloadValidationException
import com.svdatcore.core.downloader.exception.TooManyErrorException
import com.svdatcore.core.downloader.part.*
import com.svdatcore.core.downloader.utils.*
import com.svdatcore.core.downloader.utils.speedlimiter.SpeedLimiter
import com.svdatcore.core.util.tryLocked
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean


/**
 * alive object that responsible for download a file
 */

class HLSDownloadJob(
    override val downloadItem: HLSDownloadItem,
    downloadManager: DownloadManager,
    val client: HttpDownloaderClient,
) : DownloadJob(
    downloadManager = downloadManager,
) {
    val listDb by downloadManager::dlListDb
    val partListDb by downloadManager::partListDb
    // replaced, never modified: it is read during the download
    @Volatile
    private var parts: List<MediaSegment> = emptyList()

    // where [parts] come from: the links of the segments are the ones of this playlist
    @Volatile
    private var playlistLink: String? = null

    /** The links of the segments may expire before the link of the video: its playlist then gives new ones. */
    private enum class LinkRenewal {
        /** the links have worked, or they are old */
        POSSIBLE,

        /** the server refuses the links, the playlist must be read again */
        REQUESTED,

        /** the links have just been read: if they are refused, reading them again would not help */
        DONE,
    }

    @Volatile
    private var linkRenewal = LinkRenewal.POSSIBLE

    private lateinit var destination: SegmentedDownloadDestination

    override fun getDestination(): DownloadDestination {
        return destination
    }

    var serverLastModified: Long? = null
        private set

    override suspend fun actualBoot() {
        initializeDestination()
        loadPartState()
        applySpeedLimit()
        downloadedSizeBeforeRetry = getDownloadedSize()
    }

    override fun initializeDestination() {
        val outFile = downloadManager.calculateOutputFile(downloadItem)
        destination = SegmentedDownloadDestination(
            outputFile = outFile,
            getAllParts = {
                getParts()
            },
            tempDirectory = downloadManager.downloadDataFolder.resolve(id.toString()),
            getFileName = {
                it.getID().toString()
            },
            appendMode = false,
            finishFile = ::addMissingDuration,
        )
    }

    private fun addMissingDuration(file: File) {
        try {
            writeMp4Duration(file, getParts().sumOf { it.duration })
        } catch (e: IOException) {
            // the film can be watched without it
            e.printStackTrace()
        }
    }

    private fun setParts(list: List<MediaSegment>) {
        list.forEach {
            if (it.isCompleted) {
                it.statusFlow.update { PartDownloadStatus.Completed }
            }
        }
        this.parts = list.toList()
    }

    val itemSaveLock = Mutex()
    val partLock = Mutex()
    private suspend fun loadPartState() {
        val mediaSegments = partLock.withLock {
            partListDb.getParts(id)
        } as? MediaSegments
        setParts(mediaSegments?.list.orEmpty())
        playlistLink = mediaSegments?.playlistLink ?: downloadItem.link
        // if nothing more can be saved, this is the state to go back to. The segments are copied because they change,
        // and the link of a playlist which was saved without it must still be saved.
        lastSavedParts = MediaSegments(parts.map { it.copy() }, mediaSegments?.playlistLink)
    }


    override suspend fun reset() {
        pause(DownloadDiscardedException())
        clearPartDownloaderList()
        setParts(emptyList())
        downloadItem.contentLength = IDownloadItem.LENGTH_UNKNOWN
        downloadItem.status = DownloadStatus.Added
        downloadItem.startTime = null
        downloadItem.completeTime = null
        downloadItem.duration = null
        downloadedSizeBeforeRetry = 0 // nothing
        saveState()
        downloadManager.onDownloadItemChange(downloadItem)
    }


    override suspend fun resume() {
        if (!_isDownloadActive.compareAndSet(expect = false, update = true)) return
        session = Any()
        resumeWithNewScope(
            newActiveScope = createAndInitializeDownloadScope(),
            isInFirstResume = true,
            isFirstAttempt = true,
        )
    }

    fun createAndInitializeDownloadScope(): CoroutineScope {
        val newActiveScope = newScopeBasedOn(scope)
            .also {
                activeDownloadScope = it
            }
        isFailureHandled.set(false)
        return newActiveScope
    }

    /**
     * @param isInFirstResume stays true for the next tries, until the link has worked once
     * @param isFirstAttempt false for the next tries: the window of the download must not open again for each of them
     */
    private suspend fun resumeWithNewScope(
        newActiveScope: CoroutineScope,
        isInFirstResume: Boolean,
        isFirstAttempt: Boolean = false,
    ) {

//        println(parts.filter { !it.isCompleted })
        return newActiveScope.launch {
            //boot download item from storage!
            boot()
            // if download item is booted and parts is not empty it means that we resumed that file in some point
            // but we should check if all parts are already downloaded to finish the job before hitting the server unnecessarily!
            // some segments may be missing: the application can be closed while they are deleted, once the video is made
            if (parts.isNotEmpty() && parts.all { it.isCompleted && destination.isDownloadPartValid(it) }) {
                onDownloadFinished()
                return@launch
            }
            onDownloadResuming(isFirstAttempt)
            try {
                fetchDownloadInfoAndValidate()
                // they are created when their turn comes, a long video has thousands of segments
                stopAllParts()
                clearPartDownloaderList()
                if (hasWaitedForOtherDownloads) {
                    // the list of the segments is already known: the start would be announced without asking the server
                    getIdlePart()?.connectAndVerify()?.close()
                }
                beginDownloadParts()
                newActiveScope.launch { partScheduler.watch() }
                startAutoSaver()
                downloadItem.status = DownloadStatus.Downloading
                if (downloadItem.startTime == null) {
                    downloadItem.startTime = System.currentTimeMillis()
                }
                saveState()
                onDownloadResumed()
            } catch (e: Throwable) {
                if (ExceptionUtils.isNormalCancellation(e) && !newActiveScope.isActive) {
                    // it is already handled by the one who has cancelled this scope
                    return@launch
                }
                e.printStackIfNOtUsual()
                val shouldStop = when {
                    ExceptionUtils.isNormalCancellation(e) -> true
                    // not enough memory for example, a queue would wait forever for the end of this download
                    e !is Exception -> true
                    e is DownloadValidationException -> e.isCritical()
                    else -> false
                }
                if (shouldStop) {
                    // this function called from activeDownloadScope
                    // so we change the scope here to prevent cancel this suspend function
                    scope.launch {
                        pause(e)
                    }
                } else {
                    downloadFailedRetryOrPause(
                        e = e,
                        isInFirstResume = isInFirstResume,
                    )
                }
            }
        }.join()
    }


    override fun getDownloadedSize(): Long {
        return getParts().sumOf {
            it.howMuchProceed()
        }
    }


    fun onPreferredConnectionCountChanged() {
        activeDownloadScope?.launch {
            beginDownloadParts()
        }
    }

    override suspend fun changeConfig(
        updater: (IDownloadItem) -> Unit,
        extraConfig: DownloadJobExtraConfig?
    ): IDownloadItem {
        boot()
        val previousItem = downloadItem.copy()
        val newItem = previousItem.copy().apply(updater)
        val previousDestination = downloadManager.calculateOutputFile(previousItem)
        val newDestination = downloadManager.calculateOutputFile(newItem)
        val shouldUpdateDestination = previousDestination != newDestination
        if (shouldUpdateDestination) {
            if (isDownloadActive.value) {
                pause()
            }
            destination.moveOutput(newDestination)
        }
        // if there is no error update the actual download item
        // pausing has just changed the status
        downloadItem.applyFrom(newItem.copy(status = downloadItem.status))
        if (shouldUpdateDestination) {
            // destination should be closed for now!
            initializeDestination()
        }
        if (previousItem.preferredConnectionCount != downloadItem.preferredConnectionCount) {
            onPreferredConnectionCountChanged()
        }
        val isPlaylistChanged = previousItem.link != downloadItem.link ||
                (extraConfig as? HLSDownloadJobExtraConfig)?.hlsManifest != null
        val mustRestart = isPlaylistChanged && isDownloadActive.value
        if (mustRestart) {
            // the segments must not be replaced while they are being received
            pause()
        }
        applySpeedLimit()
        extraConfig?.let {
            extraConfigsReceived(extraConfig)
        }
        saveDownloadItem()
        // it is completed if the pause came too late
        if (mustRestart && downloadItem.status != DownloadStatus.Completed) {
            // nobody waits for the server here
            scope.launch { resume() }
        }
        return downloadItem
    }

    private fun applySpeedLimit() {
        speedLimiter.bytesPerSecond(bytesPerSecond = downloadItem.speedLimit)
    }

    fun getRequestedThreadCount(): Int {
        return downloadItem.preferredConnectionCount
            ?: downloadManager.settings.defaultThreadCount
    }


    private val partScheduler = PartScheduler(
        getPartDownloaders = ::getPartDownloaderList,
        getConnectionCount = ::getRequestedThreadCount,
        getNextPart = ::getIdlePart,
        canReconnect = { true },
        // a stopped segment would restart from its beginning, the active ones go to their end
        onTooManyConnections = { _, _ -> },
    )

    private fun beginDownloadParts() {
        activeDownloadScope?.launch {
            partScheduler.fillConnections()
        }
    }

    private fun getIdlePart(): HLSPartDownloader? {
        val nextPart = parts.firstOrNull {
            !it.isCompleted && partDownloaderList[it.getID()]?.active != true
        } ?: return null
        return getOrCreatePartDownloader(nextPart)
    }

    private fun onPartHaveToManyError(throwable: Throwable) {
        var paused = false
        if (throwable is DownloadValidationException) {
            if (throwable.isCritical()) {
                //stop the whole job! as we have big problem here
                paused = true
                scope.launch {
                    pause(throwable)
                }
            }
        }
        val allHaveError = partDownloaderList.values
            .filter { it.active }
            .all {
                it.injured()
            }
        if (allHaveError && !paused && !partScheduler.hasReceivedRecently()) {
//            println("all have error!")
            downloadFailedRetryOrPause(
                e = throwable,
                isInFirstResume = false,
            )
        }
    }

    // for this download job only, it has higher priority than download manager settings
    var _maxAllowedRetries: Int? = null
    fun getMaxAllowedRetries(): Int {
        return _maxAllowedRetries ?: downloadManager.settings.maxDownloadRetryCount
    }

    var failedDownloadTries = 0
    private var downloadedSizeBeforeRetry = 0L

    private var retryJob: Job? = null

    private val retryLock = Mutex()

    /** From a start to the next pause: a failure must not restart a download which was paused in the meantime. */
    @Volatile
    private var session: Any? = null

    // a pause and the beginning of a retry must see each other
    private val sessionLock = Any()

    // the connections fail together when the network is cut: it is only one failure
    private val isFailureHandled = AtomicBoolean(false)

    override fun isRefusedByBusyServer(): Boolean = partScheduler.isRefusedByBusyServer()

    // I have to improve this function to not allow accessing it concurrently
    private fun downloadFailedRetryOrPause(
        e: Throwable,
        isInFirstResume: Boolean,
    ) {
        val failedSession = session ?: return
        if (!isFailureHandled.compareAndSet(false, true)) return
        //moving to the main scope and request to cancel activeDownload scope!
        scope.launch {
            if (mustWaitForOtherDownloads(e)) {
                failedDownloadTries = 0
                // this may take long enough for the links to expire
                linkRenewal = LinkRenewal.POSSIBLE
                onDownloadWaiting()
                retry(isInFirstResume, failedSession)
                return@launch
            }
            if (mustRenewLinks(e)) {
                failedDownloadTries = 0
                linkRenewal = LinkRenewal.REQUESTED
                retry(isInFirstResume, failedSession)
                return@launch
            }
            if (isInFirstResume && failedDownloadTries == 0 && shouldStopAtFirstError(e)) {
                pause(e)
                return@launch
            }
            // can't proceed
            if (e is DownloadValidationException && e.isCritical()) {
                pause(e)
                return@launch
            }
            val downloadedSize = getDownloadedSize()
            if (downloadedSize > downloadedSizeBeforeRetry) {
                // download had progress! so we reset it
                failedDownloadTries = 0
            } else {
                failedDownloadTries++
            }
            downloadedSizeBeforeRetry = downloadedSize

            // we always have one try (the initial resume action), after that others are retries!
            val retriedCount = (failedDownloadTries - 1).coerceAtLeast(0)
            if (retriedCount < getMaxAllowedRetries()) {
                retry(isInFirstResume, failedSession)
            } else {
                pause(TooManyErrorException(e))
            }
        }
    }

    private fun retry(isInFirstResume: Boolean, failedSession: Any) {
        scope.launch {
            val newScopeResult = retryLock.tryLocked {
                val job = async(start = CoroutineStart.LAZY) {
                    saveState()
                    cancelDownloadScope()
                    stopAllParts()
                    val wait = RetryDelays.after(failedDownloadTries)
                    _status.update { DownloadJobStatus.Retrying(wait.inWholeMilliseconds) }
                    delay(wait)
                    createAndInitializeDownloadScope()
                }
                synchronized(sessionLock) {
                    if (session === failedSession) retryJob = job else job.cancel()
                }
                job.await()
            }
            newScopeResult.getOrNull()?.let {
                resumeWithNewScope(it, isInFirstResume)
            }
        }
    }

    private fun mustRenewLinks(e: Throwable): Boolean =
        ExceptionUtils.isLinkRefused(e) && isPlaylistKnown() && linkRenewal == LinkRenewal.POSSIBLE

    // the link of the video may have been changed without its playlist, the links of the previous one may have expired
    private fun isPlaylistKnown(): Boolean = parts.isNotEmpty() && playlistLink == downloadItem.link

    // the list of the segments comes from the server
    override fun hasLinkWorkedBefore(): Boolean = super.hasLinkWorkedBefore() || parts.isNotEmpty()


    private fun onPartStatusChanged(
        partDownloader: HLSPartDownloader,
        partStatus: PartDownloadStatus,
    ) {
        when (partStatus) {
            is PartDownloadStatus.Canceled -> {
                destination.onPartCancelled(partDownloader.part)
            }

            PartDownloadStatus.Completed -> {
                destination.onPartCancelled(partDownloader.part)
                destroyPartDownloader(partDownloader.part)
                usualSilence.onLongestWait(partDownloader.meter.longestWait)
                if (linkRenewal == LinkRenewal.DONE) {
                    linkRenewal = LinkRenewal.POSSIBLE
                }
                partScheduler.onPartFinished()
                if (parts.all { it.isCompleted }) {
                    onDownloadFinished()
                } else {
                    beginDownloadParts()
                }
            }

            PartDownloadStatus.ReceivingData -> {}
            PartDownloadStatus.Connecting -> {}
            PartDownloadStatus.IDLE -> {}
        }
    }


    private fun clearPartDownloaderList() {
        synchronized(partDownloaderList) {
            partDownloaderList.values.toList().forEach {
                destroyPartDownloader(it.part)
            }
        }
    }

    private val speedLimiter = SpeedLimiter()
    private val usualSilence = UsualSilence()

    private val partDownloaderList = ConcurrentHashMap<Long, HLSPartDownloader>()
    private val listenerJobs: MutableMap<Long, Job> = ConcurrentHashMap<Long, Job>()
    private fun getPartDownloaderList(): List<HLSPartDownloader> {
        synchronized(partDownloaderList) {
            return partDownloaderList.map { it.value }
        }
    }

    private fun getOrCreatePartDownloader(part: MediaSegment): HLSPartDownloader {
        synchronized(partDownloaderList) {
            return partDownloaderList.getOrPut(part.getID()) {
                HLSPartDownloader(
                    credentials = downloadItem,
                    part = part,
                    getDestWriter = {
                        destination.getWriterFor(part)
                    },
                    client = client,
                    speedLimiters = listOf(
                        downloadManager.speedLimiter,
                        speedLimiter,
                    ),
                    isTransportStreamStart = parts.transportStreamStart()?.getID() == part.getID(),
                ).also { partDownloader: HLSPartDownloader ->
                    partDownloader.silenceLimit = usualSilence.limit
                    partDownloader.onTooManyErrors = {
                        onPartHaveToManyError(it)
                    }
                    //we should close that scope after we don't need it anymore!
                    listenerJobs[part.getID()] = partDownloader.statusFlow.onEach { status ->
                        //TODO probably bug here
                        onPartStatusChanged(partDownloader, status)
                    }.launchIn(scope)
                }
            }
        }
    }

    private fun destroyPartDownloader(part: MediaSegment) {
        listenerJobs.remove(part.getID())?.cancel()
        partDownloaderList.remove(part.getID())
    }

    private suspend fun fetchDownloadInfoAndValidate(
    ) {
        if (!isPlaylistKnown()) {
            val response = readPlaylist()
            updateParts(response.hlsManifest, response.playlistUrl)
        } else if (linkRenewal == LinkRenewal.REQUESTED) {
            renewLinks(readPlaylist())
        }
        // at this point we have all the parts we need either by hitting remote or they are already in destination
        // before proceed we should check the downloaded parts and remove the "isCompleted" flag if they are missing
        parts
            .filter { it.isCompleted }
            .forEach {
                // redownload invalid parts
                if (!destination.isDownloadPartValid(it)) {
                    it.isCompleted = false
                    it.resetCurrent()
                    // its next connection would be taken for a completed one
                    it.statusFlow.value = PartDownloadStatus.IDLE
                }
            }

        saveState()
    }

    /** Takes the segments of the [playlist] of the current link. Nothing must be downloading. */
    private fun updateParts(
        playlist: MediaPlaylist,
        playlistUrl: String?,
    ) {
        val newParts = playlist.toDownloadParts().let {
            // the link of the video only leads to the playlist, which is at another address
            if (playlistUrl != null && playlistUrl != downloadItem.link) it.withLinksFrom(playlistUrl) else it
        }
        downloadItem.duration = newParts.sumOf { it.duration }
        // they would go on with the previous links
        clearPartDownloaderList()
        setParts(parts.updatedTo(newParts))
        playlistLink = downloadItem.link
        // smaller than before if it is another video
        downloadedSizeBeforeRetry = getDownloadedSize()
    }

    private fun renewLinks(response: HLSResponseInfo) {
        // nobody asked for another video: what is downloaded must not be lost
        if (parts.hasSameSegmentsAs(response.hlsManifest.toDownloadParts())) {
            updateParts(response.hlsManifest, response.playlistUrl)
        }
    }

    private suspend fun readPlaylist(): HLSResponseInfo {
        val response = client.connect(
            downloadItem, null, null
        ).use {
            HLSResponseInfo.fromConnection(it)
        }
        linkRenewal = LinkRenewal.DONE
        return response
    }

    suspend fun cancelDownloadScope() {
        activeDownloadScope?.coroutineContext?.job?.cancelAndJoin()
        activeDownloadScope = null
    }

    suspend fun cancelRetry() {
        val job = synchronized(sessionLock) {
            session = null
            retryJob.also { retryJob = null }
        }
        // until its end, it could still change the status
        job?.cancelAndJoin()
    }

    suspend fun stopAllParts() {
        withContext(Dispatchers.IO) {
            partDownloaderList.values.onEach {
                it.stop()
            }.onEach {
                it.join()
                it.awaitIdle()
                // its last status may be replaced before anyone sees it: an old writer would continue at a wrong place
                destination.onPartCancelled(it.part)
            }
        }
    }

    override suspend fun pause(throwable: Throwable) {
        boot()
        failedDownloadTries = 0
        cancelRetry()
        cancelDownloadScope()
        stopAllParts()
        linkRenewal = LinkRenewal.POSSIBLE
        onDownloadCanceled(throwable)
    }

    override fun onDownloadFinishedBeforeSave() {
        downloadItem.contentLength = destination.outputFile.length()
    }

    @Volatile
    private var lastSavedDownloadItem: HLSDownloadItem? = null

    @Volatile
    private var lastSavedParts = MediaSegments(emptyList())

    private suspend fun saveDownloadItem() {
        itemSaveLock.withLock {
            val copy = downloadItem.copy()
            if (lastSavedDownloadItem != downloadItem) {
                listDb.update(downloadItem)
                lastSavedDownloadItem = copy
            }
        }
    }

    private suspend fun saveParts() {
        partLock.withLock {
            // what is received of a segment is not kept: without this, the same file would be written every second
            val copy = MediaSegments(
                list = getParts().map { if (it.isCompleted) it.copy() else it.copy(current = 0) },
                playlistLink = playlistLink,
            )
            if (lastSavedParts != copy) {
                destination.flush()
                partListDb.setParts(id, copy)
                lastSavedParts = copy
            }
        }
    }

    override suspend fun actualSaveState() {
        saveDownloadItem()
        saveParts()
    }

    override suspend fun actualRestoreState() {
        clearPartDownloaderList()
        setParts(lastSavedParts.list.map { it.copy() })
        playlistLink = lastSavedParts.playlistLink
    }

    fun getParts(): List<MediaSegment> {
        return parts
    }

    override fun reloadSettings() {
        onPreferredConnectionCountChanged()
    }

    override suspend fun extraConfigsReceived(config: DownloadJobExtraConfig) {
        if (config !is HLSDownloadJobExtraConfig) return
        config.hlsManifest?.let {
            updateParts(it, config.playlistUrl)
            saveParts()
        }
    }
}

