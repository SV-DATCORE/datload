package com.svdatcore.datload.shared.torrent.download

import arrow.core.Option
import arrow.core.getOrElse
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * mutable like every [IDownloadItem]: the download manager updates the item it keeps
 *
 * @property name the one of the folder of the torrent, or of its only file
 */
@Serializable
@SerialName("torrent")
data class TorrentDownloadItem(
    override var id: Long,
    override var folder: String,
    override var name: String,
    override var link: String,
    override var contentLength: Long = IDownloadItem.LENGTH_UNKNOWN,
    override var downloadPage: String? = null,
    override var dateAdded: Long,
    override var startTime: Long? = null,
    override var completeTime: Long? = null,
    override var status: DownloadStatus = DownloadStatus.Added,
    override var preferredConnectionCount: Int? = null,
    override var speedLimit: Long = 0,
    override var fileChecksum: String? = null,
    override var headers: Map<String, String>? = null,
    override var selectedFiles: List<Int>? = null,
) : IDownloadItem, ITorrentCredentials {
    override fun copy(
        id: Option<Long>,
        folder: Option<String>,
        name: Option<String>,
        link: Option<String>,
        contentLength: Option<Long>,
        downloadPage: Option<String?>,
        dateAdded: Option<Long>,
        startTime: Option<Long?>,
        completeTime: Option<Long?>,
        status: Option<DownloadStatus>,
        preferredConnectionCount: Option<Int?>,
        speedLimit: Option<Long>,
        fileChecksum: Option<String?>,
    ): TorrentDownloadItem = copy(
        id = id.getOrElse { this.id },
        folder = folder.getOrElse { this.folder },
        name = name.getOrElse { this.name },
        link = link.getOrElse { this.link },
        contentLength = contentLength.getOrElse { this.contentLength },
        downloadPage = downloadPage.getOrElse { this.downloadPage },
        dateAdded = dateAdded.getOrElse { this.dateAdded },
        startTime = startTime.getOrElse { this.startTime },
        completeTime = completeTime.getOrElse { this.completeTime },
        status = status.getOrElse { this.status },
        preferredConnectionCount = preferredConnectionCount.getOrElse { this.preferredConnectionCount },
        speedLimit = speedLimit.getOrElse { this.speedLimit },
        fileChecksum = fileChecksum.getOrElse { this.fileChecksum },
    )

    override fun copy(
        link: Option<String>,
        downloadPage: Option<String?>,
    ): TorrentDownloadItem = copy(
        link = link.getOrElse { this.link },
        downloadPage = downloadPage.getOrElse { this.downloadPage },
    )

    override fun validateItem() = validateCredentials()

    override fun validateCredentials() = validateTorrent()

    override fun withCredentials(credentials: IDownloadCredentials): TorrentDownloadItem = apply {
        if (credentials is ITorrentCredentials) {
            link = credentials.link
            downloadPage = credentials.downloadPage
            headers = credentials.headers
            selectedFiles = credentials.selectedFiles
        }
    }

    internal fun applyFrom(other: TorrentDownloadItem) {
        id = other.id
        folder = other.folder
        name = other.name
        link = other.link
        contentLength = other.contentLength
        downloadPage = other.downloadPage
        dateAdded = other.dateAdded
        startTime = other.startTime
        completeTime = other.completeTime
        status = other.status
        preferredConnectionCount = other.preferredConnectionCount
        speedLimit = other.speedLimit
        fileChecksum = other.fileChecksum
        headers = other.headers
        selectedFiles = other.selectedFiles
    }
}
