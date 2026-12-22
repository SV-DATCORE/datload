package com.svdatcore.core.downloader.downloaditem.http

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.core.downloader.connection.response.expectSuccess
import com.svdatcore.core.downloader.destination.DownloadDestination
import com.svdatcore.core.downloader.destination.SimpleDownloadDestination
import com.svdatcore.core.downloader.downloaditem.DownloadJob
import com.svdatcore.core.downloader.downloaditem.DownloadJobExtraConfig
import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.RetryDelays
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.core.downloader.exception.DownloadValidationException
import com.svdatcore.core.downloader.exception.PrepareDestinationFailedException
import com.svdatcore.core.downloader.exception.FileChangedException
import com.svdatcore.core.downloader.exception.ServerResumeSupportChangeException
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration
import kotlin.time.measureTimedValue


/**
 * alive object that responsible for download a file
 */

class HttpDownloadJob(
    override val downloadItem: HttpDownloadItem,
    downloadManager: DownloadManager,
    val client: HttpDownloaderClient,
) : DownloadJob(
    downloadManager = downloadManager,
) {
    val listDb by downloadManager::dlListDb
    val partListDb by downloadManager::partListDb
    // replaced, never modified: it is read while parts are split
    @Volatile
    private var parts: List<RangedPart> = emptyList()
    private lateinit var destination: SimpleDownloadDestination
    override fun getDestination(): DownloadDestination {
        return destination
    }

    var supportsConcurrent: Boolean? = null
        private set

    var serverLastModified: Long? = null
        private set

    override suspend fun actualBoot() {
        initializeDestination()
        loadPartState()
        supportsConcurrent = when (getParts().size) {
            in 2..Int.MAX_VALUE -> true
            else -> null
        }
        applySpeedLimit()
        downloadedSizeBeforeRetry = getDownloadedSize()
    }

    override fun initializeDestination() {
        val outFile = downloadManager.calculateOutputFile(downloadItem)
        destination = SimpleDownloadDestination(
            file = outFile,
            emptyFileCreator = downloadManager.emptyFileCreator,
            appendExtensionToIncompleteDownloads = downloadManager.settings.appendExtensionToIncompleteDownloads,
            downloadId = id
        )
    }

    private fun setParts(list: List<RangedPart>) {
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
        val rangedParts = partLock.withLock {
            partListDb.getParts(id)
        } as? RangedParts
        setParts(rangedParts?.list.orEmpty())
        // if nothing more can be saved, this is the state to go back to
        lastSavedParts = parts.map { it.copy() }
    }


    // if strict mode is false part downloader going to download data without any validation of content length
    // this is only acceptable when resume is not supported and multiple get requests results multiple result
    @Volatile
    private var strictDownload = true

    override suspend fun reset() {
        pause()
        clearPartDownloaderList()
        setParts(emptyList())
        // the server may answer in another way now, nothing depends on its old answers anymore
        supportsConcurrent = null
        serverLastModified = null
        downloadItem.contentLength = IDownloadItem.LENGTH_UNKNOWN
        downloadItem.serverETag = null
        downloadItem.status = DownloadStatus.Added
        downloadItem.startTime = null
        downloadItem.completeTime = null
        strictDownload = true
        downloadedSizeBeforeRetry = 0 // nothing
        saveState()
        downloadManager.onDownloadItemChange(downloadItem)
    }


    override suspend fun resume() {
        if (!_isDownloadActive.compareAndSet(expect = false, update = true)) return
        // an old retry must not start a second time what is started here
        cancelRetry()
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
            if (parts.isNotEmpty() && parts.all { it.isCompleted }) {
                onDownloadFinished()
                return@launch
            }
            onDownloadResuming(isFirstAttempt)
            try {
                fetchDownloadInfoAndValidate()
                createPartsIfNotCreated()
                prepareDestination {
                    _status.value = DownloadJobStatus.PreparingFile(it)
                }
                if (downloadItem.contentLength == 0L) {
                    // there is nothing to ask for, and many servers refuse every range of an empty file
                    parts.forEach { it.setBlindAsCompleted() }
                    onDownloadFinished()
                    return@launch
                }
                createPartDownloaderList()
//                println("part downloaders created")
                beginDownloadParts()
                newActiveScope.launch { partScheduler.watch() }
                startAutoSaver()
                downloadItem.status = DownloadStatus.Downloading
                if (downloadItem.startTime == null) {
                    downloadItem.startTime = System.currentTimeMillis()
                }
                saveState()
                onDownloadResumed()
            } catch (e: Exception) {
                if (ExceptionUtils.isNormalCancellation(e) && !newActiveScope.isActive) {
                    // whoever stops this scope announces it too, a queue would take a second pause for another one
                    return@launch
                }
                e.printStackIfNOtUsual()
                val shouldStop = when {
                    ExceptionUtils.isNormalCancellation(e) -> true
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


    private suspend fun prepareDestination(
        onProgressUpdate: (Int?) -> Unit,
    ) {
        withContext(Dispatchers.IO) {
            destination.outputSize = downloadItem.contentLength
                .takeIf {
                    // reset size if we have a non-strict download (webpage etc.
                    strictDownload
                }
                ?.takeIf {
                    // reset output file if we can't support the file
                    supportsConcurrent != false
                }
                ?: IDownloadItem.LENGTH_UNKNOWN
            // first we try to create the folder
            // maybe the storage wasn't mounted yet, in that case we get an exception here
            // it should be here to prevent resetting the download
            try {
                destination.prepareDestinationFolder()
            } catch (e: Exception) {
                e.throwIfCancelled()
                throw PrepareDestinationFailedException(e)
            }
            if (!destination.isDownloadedPartsIsValid()) {
                //file deleted or something!
                parts.forEach { it.resetCurrent() }
                saveState()
            }
//          thisLogger().info("preparing file")
            try {
                destination.prepareFile(onProgressUpdate)
            } catch (e: Exception) {
                e.throwIfCancelled()
                throw PrepareDestinationFailedException(e)
            }
            val lastModified = serverLastModified.takeIf { downloadManager.settings.useServerLastModifiedTime }
            destination.setLastModified(lastModified)
//            thisLogger().info("file prepared")
        }
    }

    override fun getDownloadedSize(): Long {
        return getParts().sumOf {
            it.howMuchProceed()
        }
//        return partDownloaderList.values.sumOf {
//            it.progressFlow.value.value
//        }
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
        // if there is no error update the actual download item, pausing may have just changed its status
        downloadItem.applyFrom(newItem.copy(status = downloadItem.status))
        if (shouldUpdateDestination) {
            // destination should be closed for now!
            initializeDestination()
        }
        if (previousItem.preferredConnectionCount != downloadItem.preferredConnectionCount) {
            onPreferredConnectionCountChanged()
        }
        if (previousItem.link != downloadItem.link) {
            onLinkChanged()
        }
        applySpeedLimit()
        extraConfig?.let {
            extraConfigsReceived(it)
        }
        saveDownloadItem()
        return downloadItem
    }

    private fun applySpeedLimit() {
        jobThrottler.bytesPerSecond(bytesPerSecond = downloadItem.speedLimit)
    }

    fun onLinkChanged() {
        scope.launch {
            if (activeDownloadScope?.isActive == true) {
                pause()
                resume()
            }

        }
    }

    fun getRequestedPartitionCount(): Int {
        return downloadItem.preferredConnectionCount
            ?: downloadManager.settings.defaultThreadCount
    }

    private suspend fun createPartsIfNotCreated() {
        if (parts.isNotEmpty()) {
            return
        }
        if (downloadItem.contentLength == IDownloadItem.LENGTH_UNKNOWN) {
            setParts(
                listOf(RangedPart(0, null, 0))
            )
        } else {
            if (supportsConcurrent == true) {
                //split parts
                setParts(
                    splitToRange(
                        minPartSize = downloadManager.settings.minPartSize,
                        maxPartCount = getRequestedPartitionCount().toLong(),
                        size = downloadItem.contentLength,
                    ).map {
                        RangedPart(it.first, it.last)
                    })
            } else {
                setParts(
                    listOf(RangedPart(0, (downloadItem.contentLength - 1).takeIf { it >= 0 }, 0))
                )
            }

        }

//        thisLogger().info("dl_$id parts created $parts")

        saveState()
    }

    // protects the limits of the parts, and the list of them
    private val partSplitLock = Any()

    private val partScheduler = PartScheduler(
        getPartDownloaders = ::getPartDownloaderList,
        getConnectionCount = ::getRequestedPartitionCount,
        getNextPart = { getIdlePart() ?: splitSlowestPart() },
        canReconnect = { supportsConcurrent == true },
        onTooManyConnections = ::stopLastParts,
    )

    private fun beginDownloadParts() {
        activeDownloadScope?.launch {
            partScheduler.fillConnections()
        }
    }

    private fun getIdlePart(): HttpPartDownloader? {
        return getPartDownloaderList()
            .filter { !it.active && !it.part.isCompleted }
            .minByOrNull { it.part.from }
    }

    private fun splitSlowestPart(): HttpPartDownloader? {
        if (supportsConcurrent != true || !downloadManager.settings.dynamicPartCreationMode) {
            return null
        }
        val partDownloaders = getPartDownloaderList()
        val plans = SplitPlanner.plan(
            candidates = partDownloaders.filter { it.isWorking }.map { it.toSplitCandidate() },
            expectedSpeed = partDownloaders.mapNotNull { it.meter.bytesPerSecond() }
                .takeIf { it.isNotEmpty() }?.average()?.toLong(),
            minPartSize = downloadManager.settings.minPartSize,
            answerTime = partDownloaders.mapNotNull { it.meter.answerTime }.minOrNull() ?: Duration.ZERO,
        )
        synchronized(partSplitLock) {
            val newPart = plans.firstNotNullOfOrNull { it.owner.splitPart(it) } ?: return null
            parts = (parts + newPart).sortedBy { it.from }
            return getOrCreatePartDownloader(newPart)
        }
    }

    private suspend fun stopLastParts(working: List<HttpPartDownloader>, count: Int) {
        working
            .sortedByDescending { it.part.from }
            .take(count)
            .onEach {
                it.stop()
            }.onEach {
                it.join()
                it.awaitIdle()
            }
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

    // the connections fail together when the network is cut: it is only one failure
    private val isFailureHandled = AtomicBoolean(false)

    override fun isRefusedByBusyServer(): Boolean = partScheduler.isRefusedByBusyServer()

    // I have to improve this function to not allow accessing it concurrently
    private fun downloadFailedRetryOrPause(
        e: Throwable,
        isInFirstResume: Boolean,
    ) {
        if (!isFailureHandled.compareAndSet(false, true)) return
        //moving to the main scope and request to cancel activeDownload scope!
        scope.launch {
            if (mustWaitForOtherDownloads(e)) {
                failedDownloadTries = 0
                onDownloadWaiting()
                retry(isInFirstResume)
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
                retry(isInFirstResume)
            } else {
                pause(TooManyErrorException(e))
            }
        }
    }

    fun retry(isInFirstResume: Boolean) {
        scope.launch {
            val newScopeResult = retryLock.tryLocked {
                val job = async {
                    saveState()
                    cancelDownloadScope()
                    stopAllParts()
                    // a pause can't cancel this job before it knows it, so its effects are checked too
                    if (!isDownloadActive.value) return@async null
                    val wait = RetryDelays.after(failedDownloadTries)
                    _status.update {
                        if (it is DownloadJobStatus.Canceled) it
                        else DownloadJobStatus.Retrying(wait.inWholeMilliseconds)
                    }
                    delay(wait)
                    if (!isDownloadActive.value) return@async null
                    createAndInitializeDownloadScope()
                }
                retryJob = job
                job.await()
            }
            newScopeResult.getOrNull()?.let {
                resumeWithNewScope(it, isInFirstResume)
            }
        }
    }

    override fun hasLinkWorkedBefore(): Boolean =
        super.hasLinkWorkedBefore() || downloadItem.contentLength != IDownloadItem.LENGTH_UNKNOWN


    private fun onPartStatusChanged(
        partDownloader: HttpPartDownloader,
        partStatus: PartDownloadStatus,
    ) {
        when (partStatus) {
            is PartDownloadStatus.Canceled -> {
                destination.onPartCancelled(partDownloader.part)
            }

            PartDownloadStatus.Completed -> {
                destination.onPartCancelled(partDownloader.part)
                usualSilence.onLongestWait(partDownloader.meter.longestWait)
                partScheduler.onPartFinished()
                // a part which is being split is shorter before its other half is in the list
                val isDownloaded = synchronized(partSplitLock) { parts.all { it.isCompleted } }
                if (isDownloaded) {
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


    private fun createPartDownloaderList() {
        synchronized(partDownloaderList) {
            parts.forEach {
                // the silences of the previous tries say nothing about this one
                getOrCreatePartDownloader(it).silenceLimit = usualSilence.limit
            }
        }
    }

    private fun clearPartDownloaderList() {
        synchronized(partDownloaderList) {
            parts.forEach {
                destroyPartDownloader(it)
            }
        }
    }

    private val jobThrottler = SpeedLimiter()
    private val usualSilence = UsualSilence()

    private val partDownloaderList = ConcurrentHashMap<Long, HttpPartDownloader>()
    private val listenerJobs: MutableMap<Long, Job> = ConcurrentHashMap<Long, Job>()
    private fun getPartDownloaderList(): List<HttpPartDownloader> {
        synchronized(partDownloaderList) {
            return partDownloaderList.map { it.value }
        }
    }

    private fun getOrCreatePartDownloader(part: RangedPart): HttpPartDownloader {
        synchronized(partDownloaderList) {
            return partDownloaderList.getOrPut(part.from) {
                HttpPartDownloader(
                    credentials = downloadItem,
                    part = part,
                    getDestWriter = {
                        destination.getWriterFor(part)
                    },
                    client = client,
                    speedLimiters = listOf(
                        downloadManager.speedLimiter,
                        jobThrottler,
                    ),
                    strictMode = strictDownload,
                    partSplitLock = partSplitLock,
                ).also { partDownloader: HttpPartDownloader ->
                    partDownloader.silenceLimit = usualSilence.limit
                    partDownloader.onTooManyErrors = {
                        onPartHaveToManyError(it)
                    }
                    //we should close that scope after we don't need it anymore!
                    listenerJobs[part.from] = partDownloader.statusFlow.onEach { status ->
                        //TODO probably bug here
                        onPartStatusChanged(partDownloader, status)
                    }.launchIn(scope)
                }
            }
        }
    }

    private fun destroyPartDownloader(part: RangedPart) {
        listenerJobs.remove(part.from)?.cancel()
        partDownloaderList.remove(part.from)
    }

    private fun isDownloadItemIsAWebpage(): Boolean {
        return downloadItem.name.endsWith(".html", true)
    }

    private suspend fun fetchDownloadInfoAndValidate(
    ) {
//        println("fetch download ")

//        thisLogger().info("fetchDownloadInfoAndValidate")
        val (response, answerTime) = measureTimedValue { client.test(downloadItem) }
        usualSilence.onLongestWait(answerTime)
        response.expectSuccess()

        supportsConcurrent?.let { previouslyConcurrentWasSupported ->
            if (previouslyConcurrentWasSupported && !response.resumeSupport) {
                // server at some point tell us it supports resuming, and we created more than 1 part!
                // and now it says not resuming isn't supported!
                // we must stop here!
                // user must manually restart download or we should retry
                throw ServerResumeSupportChangeException()
            }
        }

        supportsConcurrent = response.resumeSupport
        serverLastModified = runCatching {
            response.lastModified?.let(TimeUtils::convertLastModifiedHeaderToTimestamp)
        }.getOrNull()
        if (response.isWebPage) {
            if (isDownloadItemIsAWebpage()) {
                // don't strict if it's a webpage let it download without checks
                strictDownload = false

                // this makes the file not resume able
                // we don't want to page downloaded with multi connection
                // so the download will be restarted [@see prepareDestination]
                supportsConcurrent = false
                downloadItem.contentLength = IDownloadItem.LENGTH_UNKNOWN
                downloadItem.serverETag = null
            } else {
                // if download was not a webpage and now this is a webpage
                // it means maybe user have to change its download link
                // we should not restart download here!
                throw FileChangedException.GotAWebPage()
            }
        }
        val totalLength = response.totalLength
        val oldServerETag = downloadItem.serverETag
        val newServerETag = response.etag
        if (downloadItem.contentLength == IDownloadItem.LENGTH_UNKNOWN) {
            //new download / or restart
            downloadItem.contentLength = totalLength ?: -1
            downloadItem.serverETag = newServerETag
        } else {
            // check if we file not changed from remote
            if (totalLength != downloadItem.contentLength) {
                throw FileChangedException.LengthChangedException(downloadItem.contentLength, totalLength ?: -1)
            }
            if (oldServerETag != null && newServerETag != null) {
                // we already know that sizes are the same,
                // but we also have etag header
                // so, we have chance to compare file contents of local and server
                if (oldServerETag != newServerETag) {
                    throw FileChangedException.ETagChangedException(oldServerETag, newServerETag)
                }
            }
        }
//            thisLogger().info("fetchDownloadInfoAndValidate :${response.code},${response.headers} ")
        saveState()
    }

    suspend fun cancelDownloadScope() {
        activeDownloadScope?.coroutineContext?.job?.cancelAndJoin()
        activeDownloadScope = null
    }

    suspend fun cancelRetry() {
        retryJob?.cancel()
        retryJob = null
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
        onDownloadCanceled(throwable)
    }

    override fun onDownloadFinishedBeforeSave() {
        if (downloadItem.contentLength == IDownloadItem.LENGTH_UNKNOWN) {
            //in case of blind part, update download item length
            if (parts.size == 1) {
                downloadItem.contentLength = parts[0].howMuchProceed()
            }
        }
    }

    @Volatile
    private var lastSavedDownloadItem: HttpDownloadItem? = null

    @Volatile
    private var lastSavedParts: List<RangedPart> = emptyList()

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
            // without the lock, the second half of a part could be missing
            val copy = synchronized(partSplitLock) { parts.map { it.copy() } }
            if (lastSavedParts != copy) {
                destination.flush()
                partListDb.setParts(id, RangedParts(copy))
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
        setParts(lastSavedParts.map { it.copy() })
    }

    fun getParts(): List<RangedPart> {
        return parts
    }

    override fun reloadSettings() {
        onPreferredConnectionCountChanged()
    }

    override suspend fun extraConfigsReceived(config: DownloadJobExtraConfig) {
        // we don't have extra configs
    }
}
