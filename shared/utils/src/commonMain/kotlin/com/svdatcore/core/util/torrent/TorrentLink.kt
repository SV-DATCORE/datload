package com.svdatcore.core.util.torrent

import java.io.File
import java.net.URI

/**
 * Where a torrent comes from.
 */
sealed interface TorrentLink {
    /**
     * @property displayName what the link calls the torrent, it is not checked by anyone
     */
    data class Magnet(val uri: String, val infoHash: String, val displayName: String?) : TorrentLink

    /**
     * a .torrent file to get from a website
     */
    data class Web(val url: String) : TorrentLink

    /**
     * a .torrent file that is already on the disk
     */
    data class LocalFile(val file: File) : TorrentLink {
        /**
         * Only reading such a file makes Windows introduce the user to the other computer.
         */
        val isOnNetwork: Boolean get() = file.path.startsWith("\\\\") || file.path.startsWith("//")
    }

    companion object {
        const val FILE_EXTENSION = "torrent"
        private const val DOT_EXTENSION = ".$FILE_EXTENSION"

        fun parse(link: String): TorrentLink? {
            val trimmed = link.trim()
            return when {
                trimmed.startsWith(MagnetLink.SCHEME, ignoreCase = true) -> MagnetLink.parse(trimmed)
                trimmed.hasScheme("http") || trimmed.hasScheme("https") -> parseWeb(trimmed)
                else -> parseLocalFile(trimmed)
            }
        }

        /**
         * two magnet links may lead to the same torrent through other people
         */
        fun leadToSameTorrent(link: String, other: String): Boolean {
            return link == other || identityOf(link)?.let { it == identityOf(other) } == true
        }

        private fun identityOf(link: String): Any? = when (val parsed = parse(link)) {
            is Magnet -> parsed.infoHash
            else -> parsed
        }

        private fun parseWeb(link: String): Web? {
            val afterScheme = link.substringAfter("://")
            val path = afterScheme.substringBefore('#').substringBefore('?').substringAfter('/', "")
            return if (path.endsWith(DOT_EXTENSION, ignoreCase = true)) Web(link) else null
        }

        private fun parseLocalFile(link: String): LocalFile? {
            if (!link.endsWith(DOT_EXTENSION, ignoreCase = true) || '\n' in link || '\u0000' in link) return null
            val file = if (link.hasScheme("file")) {
                runCatching { File(URI(link.replace(" ", "%20"))) }.getOrNull() ?: return null
            } else {
                File(link)
            }
            return if (file.isAbsolute) LocalFile(file) else null
        }

        private fun String.hasScheme(scheme: String): Boolean {
            val separator = if (scheme == "file") ":" else "://"
            return startsWith(scheme + separator, ignoreCase = true)
        }
    }
}
