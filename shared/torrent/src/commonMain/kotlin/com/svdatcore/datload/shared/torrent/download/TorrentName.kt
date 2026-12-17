package com.svdatcore.datload.shared.torrent.download

import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.shared.torrent.metadata.TorrentPaths

object TorrentName {
    /**
     * Used until the content of the torrent is known. The download then takes the real name, unless the user has chosen
     * another one.
     */
    fun placeholder(link: TorrentLink): String {
        val name = when (link) {
            is TorrentLink.Magnet -> link.displayName ?: "Torrent ${link.infoHash.take(SHORT_HASH)}"
            is TorrentLink.LocalFile -> link.file.nameWithoutExtension
            is TorrentLink.Web -> link.url.substringBefore('#').substringBefore('?').substringAfterLast('/')
                .dropLast(TorrentLink.FILE_EXTENSION.length + 1)
                .let(::decode)
        }
        return TorrentPaths.safeName(name)
    }

    private fun decode(name: String): String {
        return runCatching { java.net.URLDecoder.decode(name.replace("+", "%2B"), "UTF-8") }.getOrDefault(name)
    }

    private const val SHORT_HASH = 8
}
