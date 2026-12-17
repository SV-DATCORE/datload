package com.svdatcore.datload.shared.torrent.download

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.downloader.Downloader
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.datload.shared.torrent.engine.TorrentEngine
import com.svdatcore.datload.shared.torrent.metadata.TorrentSource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class TorrentDownloader(
    private val tools: TorrentJobTools,
) : Downloader<TorrentDownloadItem, TorrentDownloadJob, TorrentDownloadCredentials> {
    constructor(engine: TorrentEngine, source: TorrentSource, retryDelay: Duration = 5.seconds) :
            this(TorrentJobTools(engine, source, retryDelay))

    override fun createJob(item: TorrentDownloadItem, downloadManager: DownloadManager): TorrentDownloadJob {
        return TorrentDownloadJob(item, downloadManager, tools)
    }

    override fun accept(item: IDownloadItem): Boolean = item is TorrentDownloadItem

    override val downloadItemClass = TorrentDownloadItem::class
    override val downloadCredentialsClass = TorrentDownloadCredentials::class
    override val downloadJobClass = TorrentDownloadJob::class
    override val downloadItemSerializer = TorrentDownloadItem.serializer()
    override val downloadCredentialsSerializer = TorrentDownloadCredentials.serializer()

    override fun convertToCredentials(item: TorrentDownloadItem) = TorrentDownloadCredentials.from(item)
}
