package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.util.flow.combineStateFlows
import com.svdatcore.core.util.flow.mapStateFlow
import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.LinkChecker
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadCredentials
import com.svdatcore.datload.shared.torrent.download.TorrentName
import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadata
import com.svdatcore.datload.shared.torrent.metadata.TorrentSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Every change of the credentials leads to a new check, even when only the chosen files are different.
 * What is known about the torrent is kept during that time.
 *
 * @param savedMetadata what the download that is being edited already knows about its own torrent
 */
class TorrentLinkChecker(
    initialCredentials: TorrentDownloadCredentials,
    private val source: TorrentSource,
    private val savedMetadata: () -> TorrentMetadata? = { null },
) : LinkChecker<TorrentDownloadCredentials, TorrentResponseInfo, DownloadSize.Bytes>(initialCredentials) {
    private val initialLink = initialCredentials.link
    private val known = MutableStateFlow<TorrentResponseInfo?>(null)

    /**
     * null until the content of the torrent is found
     */
    val metadata: StateFlow<TorrentMetadata?> = known.mapStateFlow { it?.metadata }

    private var namedLink: String = initialCredentials.link
    private val _suggestedName = MutableStateFlow(placeholderFor(initialCredentials.link))

    /**
     * Only changes with the torrent: each value replaces the name on the screen, which the user may have edited.
     */
    override val suggestedName: StateFlow<String?> = _suggestedName.asStateFlow()

    override val downloadSize: StateFlow<DownloadSize.Bytes?> =
        combineStateFlows(metadata, credentials) { metadata, credentials ->
            metadata?.sizeOf(credentials.selectedFiles)?.let(DownloadSize::Bytes)
        }

    /**
     * a torrent may also come from a magnet link or from a file of this computer
     */
    override fun canCheck(link: String): Boolean = TorrentLink.parse(link) != null

    override fun infoUpdated(responseInfo: TorrentResponseInfo?) {
        val link = credentials.value.link
        val info = responseInfo?.takeIf { it.link == link }
        if (link != namedLink) {
            namedLink = link
            _suggestedName.value = placeholderFor(link)
        }
        if (info != null && info.link != known.value?.link) _suggestedName.value = info.metadata.name
        when {
            info != null -> known.value = info
            known.value?.link != link -> known.value = null
        }
    }

    override suspend fun actualCheck(credentials: TorrentDownloadCredentials): TorrentResponseInfo {
        // only the chosen files have changed: the website must not be asked again for each of them
        known.value?.takeIf { it.link == credentials.link }?.let { return it }
        val isSameTorrent = TorrentLink.leadToSameTorrent(credentials.link, initialLink)
        val saved = if (isSameTorrent) withContext(Dispatchers.IO) { savedMetadata() } else null
        return TorrentResponseInfo(
            link = credentials.link,
            metadata = saved ?: source.load(credentials.link, credentials.headers).metadata,
        )
    }

    private companion object {
        fun placeholderFor(link: String): String? = TorrentLink.parse(link)?.let(TorrentName::placeholder)
    }
}
