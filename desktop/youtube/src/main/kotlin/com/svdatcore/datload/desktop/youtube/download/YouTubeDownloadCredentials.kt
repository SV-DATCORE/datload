package com.svdatcore.datload.desktop.youtube.download

import arrow.core.Option
import arrow.core.getOrElse
import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.desktop.youtube.link.YouTubeLink
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

interface IYouTubeCredentials : IDownloadCredentials {
    val format: YouTubeFormat

    /**
     * @throws YouTubeException when the link is not the one of a video
     */
    fun requireYouTubeLink(): YouTubeLink {
        return YouTubeLink.parse(link)
            ?: throw YouTubeException(YouTubeFailure.INVALID_LINK, "This is not a link to a YouTube video")
    }
}

@Serializable
@SerialName("youtube")
data class YouTubeDownloadCredentials(
    override val link: String,
    override val downloadPage: String? = null,
    override val format: YouTubeFormat = YouTubeFormat.default,
) : IYouTubeCredentials {
    override fun copy(
        link: Option<String>,
        downloadPage: Option<String?>,
    ): YouTubeDownloadCredentials = copy(
        link = link.getOrElse { this.link },
        downloadPage = downloadPage.getOrElse { this.downloadPage },
    )

    override fun validateCredentials() {
        requireYouTubeLink()
    }

    companion object {
        fun from(credentials: IYouTubeCredentials): YouTubeDownloadCredentials {
            return credentials as? YouTubeDownloadCredentials ?: YouTubeDownloadCredentials(
                link = credentials.link,
                downloadPage = credentials.downloadPage,
                format = credentials.format,
            )
        }
    }
}
