package com.svdatcore.datload.shared.torrent.download

import arrow.core.Option
import arrow.core.getOrElse
import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

interface ITorrentCredentials : IDownloadCredentials {
    /**
     * what the browser sends to the website that has the .torrent file
     */
    val headers: Map<String, String>?

    /**
     * indexes of the wanted files, null for all of them
     */
    val selectedFiles: List<Int>?

    /**
     * @throws TorrentException when the link does not lead to a torrent
     */
    fun requireTorrentLink(): TorrentLink {
        return TorrentLink.parse(link)
            ?: throw TorrentException(TorrentFailure.INVALID_LINK, "This is not a link to a torrent")
    }

    fun validateTorrent() {
        requireTorrentLink()
        if (selectedFiles?.isEmpty() == true) {
            throw TorrentException(TorrentFailure.NOTHING_SELECTED, "No file of the torrent is selected")
        }
    }
}

@Serializable
@SerialName("torrent")
data class TorrentDownloadCredentials(
    override val link: String,
    override val downloadPage: String? = null,
    override val headers: Map<String, String>? = null,
    override val selectedFiles: List<Int>? = null,
) : ITorrentCredentials {
    override fun copy(
        link: Option<String>,
        downloadPage: Option<String?>,
    ): TorrentDownloadCredentials = withLink(link.getOrElse { this.link })
        .copy(downloadPage = downloadPage.getOrElse { this.downloadPage })

    override fun validateCredentials() = validateTorrent()

    /**
     * the files that were chosen mean nothing in another torrent, and the headers are only for one website
     */
    fun withLink(link: String): TorrentDownloadCredentials {
        if (link == this.link) return this
        val isSameTorrent = TorrentLink.leadToSameTorrent(link, this.link)
        return copy(link = link, headers = null, selectedFiles = selectedFiles.takeIf { isSameTorrent })
    }

    companion object {
        fun from(credentials: ITorrentCredentials): TorrentDownloadCredentials {
            return credentials as? TorrentDownloadCredentials ?: TorrentDownloadCredentials(
                link = credentials.link,
                downloadPage = credentials.downloadPage,
                headers = credentials.headers,
                selectedFiles = credentials.selectedFiles,
            )
        }
    }
}
