package com.svdatcore.core.downloader

import arrow.core.Some
import com.svdatcore.core.downloader.db.IDownloadListDb
import com.svdatcore.core.downloader.db.IDownloadPartListDb
import com.svdatcore.core.downloader.downloaditem.*
import com.svdatcore.core.downloader.downloaditem.contexts.DuplicateRemoval
import com.svdatcore.core.downloader.downloaditem.contexts.Queue
import com.svdatcore.core.downloader.downloaditem.contexts.RemovedBy
import com.svdatcore.core.downloader.downloaditem.contexts.ResumedBy
import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.contexts.ResumingInfo
import com.svdatcore.core.downloader.exception.DownloadDiscardedException
import com.svdatcore.core.downloader.utils.DuplicateFilterByPath
import com.svdatcore.core.downloader.utils.EmptyFileCreator
import com.svdatcore.core.downloader.utils.FileNameUtil
import com.svdatcore.core.downloader.utils.OnDuplicateStrategy.*
import com.svdatcore.core.util.FileNameValidator
import com.svdatcore.core.util.DownloadLinkUtils
import com.svdatcore.core.util.PathValidator
import com.svdatcore.core.util.suspendGuardedEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.svdatcore.core.downloader.utils.speedlimiter.SpeedLimiter
import java.io.File

class DownloadManager(
    val dlListDb: IDownloadListDb,
    val partListDb: IDownloadPartListDb,
    val settings: DownloadSettings,
    val emptyFileCreator: EmptyFileCreator,
    private val downloaderRegistry: DownloaderRegistry,
    val downloadDataFolder: File
) : DownloadManagerMinimalControl {

    val scope = CoroutineScope(SupervisorJob())

    private val bootGuard = suspendGuardedEntry()
    suspend fun awaitBoot() {
        bootGuard.awaitDone()
    }

    //make ready to resume download
    suspend fun boot() {
        bootGuard.action {
            createJobForPendingDownloads()
        }
    }

    private val contextContainer = ContextProvider()

    private suspend fun createJobForPendingDownloads() {
        dlListDb.getAll().filter {
            it.status != DownloadStatus.Completed
        }.forEach {
            createJob(it).boot()
        }
    }

    @Volatile
    var downloadJobs = listOf<DownloadJob>()
        private set

    private val dbAddSync = Mutex()

    suspend fun addDownload(
        props: NewDownloadItemProps
    ): Long = addDownloads(listOf(props)).single()

    /**
     * The downloads are read from the disk once for the whole list: with a long history, reading them again for each
     * new link would delay the start of the first one.
     */
    suspend fun addDownloads(
        newDownloads: List<NewDownloadItemProps>
    ): List<Long> {
        if (newDownloads.isEmpty()) return emptyList()
        return dbAddSync.withLock {
            var existingDownloads = dlListDb.getAll()
            newDownloads.map { props ->
                props.validate()
                existingDownloads = resolveDuplicates(props, existingDownloads)
                val job = createNewDownload(props, existingDownloads)
                existingDownloads = existingDownloads + job.downloadItem
                contextContainer.setContext(job.id, props.context)
                onDownloadAdded(job.downloadItem)
                job.id
            }
        }
    }

    private fun NewDownloadItemProps.validate() {
        downloadItem.validateItem()
        val folder = downloadItem.folder
        val name = downloadItem.name
        require(PathValidator.isValidPath(folder)) { "folder of new download is not valid: $folder" }
        require(PathValidator.canWriteToThisPath(folder)) { "can't write to this new download's folder: $folder" }
        require(FileNameValidator.isValidFileName(name)) { "name of new download is not valid: $name" }
    }

    /** @return the downloads which are still there */
    private suspend fun resolveDuplicates(
        props: NewDownloadItemProps,
        existingDownloads: List<IDownloadItem>,
    ): List<IDownloadItem> {
        val duplicateFinder = DuplicateFilterByPath(File(props.downloadItem.folder, props.downloadItem.name))
        val duplicates = existingDownloads.filter(duplicateFinder::isDuplicate)
        if (duplicates.isEmpty()) return existingDownloads
        return when (props.onDuplicateStrategy) {
            // the new one gets another name
            AddNumbered -> existingDownloads
            OverrideDownload -> {
                duplicates.forEach {
                    deleteDownload(it.id, { true }, RemovedBy(DuplicateRemoval))
                }
                val removedIds = duplicates.map { it.id }.toSet()
                existingDownloads.filter { it.id !in removedIds }
            }

            Abort -> error("Aborting add download that already exists")
        }
    }

    private suspend fun createNewDownload(
        props: NewDownloadItemProps,
        existingDownloads: List<IDownloadItem>,
    ): DownloadJob {
        val newItem = props.downloadItem
        val name = FileNameUtil.numberedIfExists(
            File(newItem.folder, newItem.name)
        ).first { candidateNewFile ->
            existingDownloads.none {
                it.name == candidateNewFile.name && it.folder == candidateNewFile.parent
            }
        }.name
        val dateAdded = newItem.dateAdded
            .takeIf { it != 0L }
            ?: System.currentTimeMillis()
        val downloadItem = newItem.copy(
            id = Some(dlListDb.getLastId() + 1),
            name = Some(name),
            dateAdded = Some(dateAdded),
            startTime = Some(null),
            completeTime = Some(null),
            status = Some(DownloadStatus.Added)
        )
        dlListDb.add(downloadItem)
        return createJob(downloadItem).apply {
            boot()
            props.extraConfig?.let { extraConfigsReceived(it) }
        }
    }

    private val jobModificationLock = Any()
    private fun createJob(downloadItem: IDownloadItem): DownloadJob {
        val job = downloaderRegistry.createJob(
            downloadItem,
            this,
        )
//        thisLogger().info("download job for $id created")
        synchronized(jobModificationLock) {
            downloadJobs = downloadJobs + job
        }
        return job
    }

    /** The completed downloads have no job: two actions on one of them at the same time must share the new one. */
    private fun getOrCreateJob(downloadItem: IDownloadItem, onCreated: () -> Unit = {}): DownloadJob {
        return synchronized(jobModificationLock) {
            getDownloadJob(downloadItem.id) ?: createJob(downloadItem).also { onCreated() }
        }
    }

    suspend fun deleteDownload(
        id: Long,
        alsoRemoveFile: (IDownloadItem) -> Boolean,
        context: DownloadItemContext = EmptyContext,
    ) {
        kotlin.runCatching { getDownloadJob(id)?.pause(DownloadDiscardedException()) }
        val itemToDelete = dlListDb.getById(id) ?: return
        val job = getOrCreateJob(itemToDelete).apply { boot() }
        // at this point: job will be created (and booted) if it was not created before
        contextContainer.updateContext(id) { it + context }
        val removeOutputFile = if (itemToDelete.status == DownloadStatus.Completed) {
            alsoRemoveFile(itemToDelete)
        } else {
            // always remove file if download is not finished!
            true
        }
        // once the files are deleted, the item must not stay in the list even if the caller is cancelled
        withContext(NonCancellable) {
            // the UI calls this function from its own thread, deleting files may take some time
            withContext(Dispatchers.IO) {
                job.downloadRemoved(removeOutputFile)
            }
            deleteJob(job.id)
            dlListDb.remove(itemToDelete)
            partListDb.removeParts(id)
        }
        listOfJobsEvents.tryEmit(
            DownloadManagerEvents.OnJobRemoved(itemToDelete, contextContainer.getContext(id))
        )
        contextContainer.removeContext(id)
    }

    private fun deleteJob(
        id: Long,
    ) {
        synchronized(jobModificationLock) {
            val jobToDelete = downloadJobs.find {
                it.id == id
            }
            jobToDelete?.let {
                it.close()
                downloadJobs = downloadJobs.minusElement(it)
            }
        }
    }

    suspend fun pause(id: Long, context: DownloadItemContext = EmptyContext) {
        val job = getDownloadJob(id) ?: return
        contextContainer.updateContext(id) { it + context }
        job.pause()
    }

    suspend fun resume(id: Long, context: DownloadItemContext = EmptyContext) {
        val job = getDownloadJob(id) ?: run {
            dlListDb.getById(id)?.let {
                getOrCreateJob(it)
            }
        }
        job?.let {
            contextContainer.updateContext(id) { it + context }
            it.resume()
        }
    }

    suspend fun reset(id: Long, context: DownloadItemContext = EmptyContext) {
        val job = getDownloadJob(id) ?: run {
            dlListDb.getById(id)?.let {
                getOrCreateJob(it)
            }
        }
        job?.let {
            contextContainer.updateContext(id) { it + context }
            it.reset()
        }
    }

    private fun getDownloadJob(id: Long): DownloadJob? {
//        thisLogger().info("finding job for $id")
        return downloadJobs.find {
            it.id == id
        }.also {
            if (it == null) {
//                thisLogger().info("there is no job for dl_$id")
            } else {
//                thisLogger().info("job found for dl_$id")
            }
        }
    }

    internal fun isResumedByQueue(id: Long): Boolean =
        contextContainer.getContext(id)[ResumedBy]?.by is Queue

    internal fun isAnotherDownloadUsingServerOf(item: IDownloadItem): Boolean =
        downloadJobs.any {
            it.id != item.id &&
                    it.status.value == DownloadJobStatus.Downloading &&
                    // otherwise two downloads that the server refuses would wait for each other
                    !it.isRefusedByBusyServer() &&
                    haveSameServer(it.id, item.id)
        }

    suspend fun getDownloadList(): List<IDownloadItem> {
        return dlListDb.getAll()
    }

    fun onDownloadResuming(downloadItem: IDownloadItem, resumeInfo: ResumingInfo) {
        contextContainer.updateContext(downloadItem.id) { it + resumeInfo }
        listOfJobsEvents.tryEmit(
            DownloadManagerEvents.OnJobStarting(
                downloadItem,
                contextContainer.getContext(downloadItem.id)
            )
        )
    }

    fun onDownloadResumed(downloadItem: IDownloadItem) {
        listOfJobsEvents.tryEmit(
            DownloadManagerEvents.OnJobStarted(
                downloadItem,
                contextContainer.getContext(downloadItem.id)
            )
        )
    }

    fun onDownloadWaiting(downloadItem: IDownloadItem) {
        listOfJobsEvents.tryEmit(
            DownloadManagerEvents.OnJobWaiting(
                downloadItem,
                contextContainer.getContext(downloadItem.id)
            )
        )
    }

    fun onDownloadAdded(downloadItem: IDownloadItem) {
        listOfJobsEvents.tryEmit(
            DownloadManagerEvents.OnJobAdded(
                downloadItem,
                contextContainer.getContext(downloadItem.id)
            )
        )
    }

    fun onDownloadCanceled(downloadItem: IDownloadItem, throwable: Throwable) {
        listOfJobsEvents.tryEmit(
            DownloadManagerEvents.OnJobCanceled(
                downloadItem,
                contextContainer.getContext(downloadItem.id),
                throwable,
            )
        )
    }

    fun onDownloadFinished(downloadItem: IDownloadItem) {
        scope.launch {
            listOfJobsEvents.tryEmit(
                DownloadManagerEvents.OnJobCompleted(
                    downloadItem,
                    contextContainer.getContext(downloadItem.id)
                )
            )
            deleteJob(downloadItem.id)
        }
    }

    fun onDownloadItemChange(downloadItem: IDownloadItem) {
        scope.launch {
            listOfJobsEvents.tryEmit(
                DownloadManagerEvents.OnJobChanged(
                    downloadItem,
                    contextContainer.getContext(downloadItem.id)
                )
            )
        }
    }

    override suspend fun startJob(id: Long, context: DownloadItemContext) {
        resume(id, context)
    }

    override suspend fun stopJob(id: Long, context: DownloadItemContext) {
        pause(id, context)
    }

    override fun canActivateJob(id: Long): Boolean {
        val job = downloadJobs.find { id == it.id }
        val status = job?.status?.value
//        println("job status $status")
        return status is DownloadJobStatus.CanBeResumed
    }

    override fun haveSameServer(id: Long, otherId: Long): Boolean {
        val host = getServerOf(id) ?: return false
        return host == getServerOf(otherId)
    }

    private fun getServerOf(id: Long): String? =
        getDownloadJob(id)?.let { DownloadLinkUtils.getHost(it.downloadItem.link) }

    suspend fun stopAll(
        context: DownloadItemContext = EmptyContext,
    ) {
        downloadJobs.filter {
            // also the ones which prepare their file or wait for the network: they would start by themselves
            it.status.value is DownloadJobStatus.IsActive
        }.map {
            scope.async {
                pause(it.id, context)
            }
        }.awaitAll()
    }

    fun getActiveCount(): Int {
        return downloadJobs.filter {
            it.status.value is DownloadJobStatus.IsActive
        }.size
    }

    fun calculateOutputFile(downloadItem: IDownloadItem): File {
        return File(downloadItem.folder, downloadItem.name)
    }

    fun getJobStatusOf(id: Long): DownloadJobStatus? {
        return downloadJobs.find {
            it.id == id
        }?.status?.value
    }

    override val listOfJobsEvents: MutableSharedFlow<DownloadManagerEvents> =
        // an event which does not fit in is lost, and many downloads can be added at once
        MutableSharedFlow(extraBufferCapacity = 1024)

    //global speed limiter
    internal val speedLimiter = SpeedLimiter()
    fun limitGlobalSpeed(bytePerSecond: Long) {
        speedLimiter.bytesPerSecond(bytePerSecond)
    }

    fun reloadSetting() {
        for (downloadJob in downloadJobs) {
            downloadJob.reloadSettings()
        }
    }

    suspend fun updateDownloadItem(
        id: Long,
        downloadJobExtraConfig: DownloadJobExtraConfig?,
        updater: (IDownloadItem) -> Unit,
    ) {
        var wasCreated = false
        val job = getDownloadJob(id) ?: run {
            dlListDb.getById(id)?.let {
                getOrCreateJob(it, onCreated = { wasCreated = true })
            }
        } ?: return
        val updated = job.changeConfig(updater, downloadJobExtraConfig)
        if (wasCreated && updated.status == DownloadStatus.Completed) {
            deleteJob(job.id)
        }
        onDownloadItemChange(updated)
    }

}
