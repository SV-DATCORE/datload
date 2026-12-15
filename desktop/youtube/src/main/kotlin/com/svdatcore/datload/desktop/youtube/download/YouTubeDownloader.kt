package com.svdatcore.datload.desktop.youtube.download

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.downloader.Downloader
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.datload.desktop.youtube.ytdlp.YouTubeEngine
import kotlinx.coroutines.sync.Mutex
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class YouTubeDownloader(
    private val engine: YouTubeEngine,
    private val speedLimits: SpeedLimits,
    private val retryDelay: Duration = 3.seconds,
    private val delivery: FileDelivery = FileDelivery(),
) : Downloader<YouTubeDownloadItem, YouTubeDownloadJob, YouTubeDownloadCredentials> {
    // shared by the jobs, so that two of them never choose the same file name
    private val naming = Mutex()

    override fun createJob(item: YouTubeDownloadItem, downloadManager: DownloadManager): YouTubeDownloadJob {
        return YouTubeDownloadJob(item, downloadManager, engine, speedLimits, retryDelay, delivery, naming)
    }

    override fun accept(item: IDownloadItem): Boolean = item is YouTubeDownloadItem

    override val downloadItemClass = YouTubeDownloadItem::class
    override val downloadCredentialsClass = YouTubeDownloadCredentials::class
    override val downloadJobClass = YouTubeDownloadJob::class
    override val downloadItemSerializer = YouTubeDownloadItem.serializer()
    override val downloadCredentialsSerializer = YouTubeDownloadCredentials.serializer()

    override fun convertToCredentials(item: YouTubeDownloadItem) = YouTubeDownloadCredentials.from(item)
}
