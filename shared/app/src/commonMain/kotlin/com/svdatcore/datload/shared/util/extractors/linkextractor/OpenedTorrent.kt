package com.svdatcore.datload.shared.util.extractors.linkextractor

import com.svdatcore.core.util.torrent.TorrentLink
import java.io.File

/**
 * What the system gives to the app when the user opens a magnet link or a .torrent file.
 */
object OpenedTorrent {
    /**
     * @return null when [argument] is something else
     */
    fun linkOf(argument: String): String? {
        return when (val link = TorrentLink.parse(argument) ?: relativeFileOf(argument)) {
            is TorrentLink.Magnet -> link.uri
            is TorrentLink.Web -> link.url
            is TorrentLink.LocalFile -> link.file.path
            null -> null
        }
    }

    private fun relativeFileOf(argument: String): TorrentLink? {
        return if (address.matchesAt(argument, 0)) null else TorrentLink.parse(File(argument).absolutePath)
    }

    // one letter would be the disk of a path on Windows
    private val address = Regex("[A-Za-z][A-Za-z0-9+.-]+:")
}
