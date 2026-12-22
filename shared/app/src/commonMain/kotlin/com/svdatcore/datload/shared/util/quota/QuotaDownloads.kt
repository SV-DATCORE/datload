package com.svdatcore.datload.shared.util.quota

import com.svdatcore.core.downloader.DownloadManagerEvents
import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.datload.shared.util.DownloadSystem
import kotlinx.coroutines.flow.Flow

/** What the quota needs to know about the downloads. */
interface QuotaDownloads {
    val events: Flow<DownloadManagerEvents>

    /** what each unfinished download has received */
    fun sizes(): Map<Long, Long>

    /** @return what was active */
    suspend fun stopActive(): HeldDownloads
    suspend fun resume(held: HeldDownloads)
}

class DownloadSystemQuotaDownloads(private val downloadSystem: DownloadSystem) : QuotaDownloads {
    private val manager get() = downloadSystem.downloadManager

    override val events get() = downloadSystem.downloadEvents

    override fun sizes(): Map<Long, Long> = manager.downloadJobs.associate { it.id to it.getDownloadedSize() }

    override suspend fun stopActive(): HeldDownloads {
        val queues = downloadSystem.queueManager.getAll().filter { it.isQueueActive }
        val active = manager.downloadJobs
            .filter { it.status.value is DownloadJobStatus.IsActive }
            .map { it.id }
        val waiting = downloadSystem.manualDownloadQueue.pendingItems.value
        if (queues.isEmpty() && active.isEmpty() && waiting.isEmpty()) return HeldDownloads()
        // a queue starts its own downloads again
        val ofQueues = queues.flatMap { it.getQueueModel().queueItems }.toSet()
        downloadSystem.stopAnything()
        return HeldDownloads(
            ids = (active + waiting).toSet() - ofQueues,
            queueIds = queues.map { it.id }.toSet(),
        )
    }

    override suspend fun resume(held: HeldDownloads) {
        val existingQueues = downloadSystem.queueManager.getAll().map { it.id }.toSet()
        held.queueIds.filter { it in existingQueues }.forEach { downloadSystem.startQueue(it) }
        // some may have been deleted, or finished in another way
        held.ids.filter(manager::canActivateJob).forEach { downloadSystem.userManualResume(it) }
    }
}
