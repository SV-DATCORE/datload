package com.svdatcore.datload.desktop.youtube.download

import arrow.core.Option
import arrow.core.getOrElse
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * mutable like every [IDownloadItem]: the download manager updates the item it keeps
 *
 * @property duration seconds
 */
@Serializable
@SerialName("youtube")
data class YouTubeDownloadItem(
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
    override var format: YouTubeFormat = YouTubeFormat.default,
    var duration: Double? = null,
) : IDownloadItem, IYouTubeCredentials {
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
    ): YouTubeDownloadItem = copy(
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
    ): YouTubeDownloadItem = copy(
        link = link.getOrElse { this.link },
        downloadPage = downloadPage.getOrElse { this.downloadPage },
    )

    override fun validateItem() = validateCredentials()

    override fun validateCredentials() {
        requireYouTubeLink()
    }

    override fun withCredentials(credentials: IDownloadCredentials): YouTubeDownloadItem = apply {
        if (credentials is IYouTubeCredentials) {
            link = credentials.link
            downloadPage = credentials.downloadPage
            format = credentials.format
        }
    }

    internal fun applyFrom(other: YouTubeDownloadItem) {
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
        format = other.format
        duration = other.duration
    }
}
