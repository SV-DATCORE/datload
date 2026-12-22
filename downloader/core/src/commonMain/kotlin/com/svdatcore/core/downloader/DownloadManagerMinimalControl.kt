package com.svdatcore.core.downloader

import com.svdatcore.core.downloader.downloaditem.DownloadItemContext
import com.svdatcore.core.downloader.downloaditem.EmptyContext
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import kotlinx.coroutines.flow.SharedFlow

sealed interface DownloadManagerEvents {
    val downloadItem: IDownloadItem
    val context: DownloadItemContext

    data class OnJobAdded(
        override val downloadItem: IDownloadItem,
        override val context: DownloadItemContext
    ) : DownloadManagerEvents

    data class OnJobChanged(
        override val downloadItem: IDownloadItem,
        override val context: DownloadItemContext
    ) : DownloadManagerEvents

    data class OnJobStarting(
        override val downloadItem: IDownloadItem,
        override val context: DownloadItemContext
    ) : DownloadManagerEvents

    data class OnJobStarted(
        override val downloadItem: IDownloadItem,
        override val context: DownloadItemContext
    ) : DownloadManagerEvents

    /**
     * The other downloads already use all the connections that the server allows. This one asks again by itself until it
     * gets its place: [OnJobStarted] comes then.
     */
    data class OnJobWaiting(
        override val downloadItem: IDownloadItem,
        override val context: DownloadItemContext
    ) : DownloadManagerEvents

    /** @property receivedSize what came from the network, the finished file may be larger or smaller */
    data class OnJobCompleted(
        override val downloadItem: IDownloadItem,
        override val context: DownloadItemContext,
        val receivedSize: Long = downloadItem.contentLength,
    ) : DownloadManagerEvents

    data class OnJobCanceled(
        override val downloadItem: IDownloadItem,
        override val context: DownloadItemContext,
        val e: Throwable
    ) : DownloadManagerEvents

    data class OnJobRemoved(
        override val downloadItem: IDownloadItem,
        override val context: DownloadItemContext
    ) : DownloadManagerEvents
}

interface DownloadManagerMinimalControl {
    suspend fun startJob(id: Long, context: DownloadItemContext = EmptyContext)
    suspend fun stopJob(id: Long, context: DownloadItemContext = EmptyContext)
    fun canActivateJob(id: Long): Boolean

    /** When this server is too busy for one of them, it is also too busy for the other one. */
    fun haveSameServer(id: Long, otherId: Long): Boolean
    val listOfJobsEvents: SharedFlow<DownloadManagerEvents>
}
