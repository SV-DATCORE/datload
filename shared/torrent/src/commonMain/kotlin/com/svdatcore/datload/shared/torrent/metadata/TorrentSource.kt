package com.svdatcore.datload.shared.torrent.metadata

import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import com.svdatcore.datload.shared.torrent.engine.TorrentEngine
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/**
 * Finds what is inside a torrent from any kind of link.
 *
 * The last ones are remembered: the window that adds a download has just shown them, and looking for the content of a
 * magnet link again may take minutes.
 */
class TorrentSource(
    private val engine: TorrentEngine,
    private val website: TorrentFileClient,
) {
    // the last one that was used is at the end
    private val remembered = LinkedHashMap<String, Torrent>(16, 0.75f, true)

    fun remembered(link: String): Torrent? = synchronized(remembered) { remembered[link] }

    /**
     * @param headers what the browser sent to the website
     * @throws TorrentException
     */
    suspend fun load(link: String, headers: Map<String, String>? = null): Torrent {
        remembered(link)?.let { return it }
        val torrent = when (val parsed = TorrentLink.parse(link)) {
            is TorrentLink.Magnet -> engine.fetch(parsed.uri)
            is TorrentLink.Web -> engine.read(website.fetch(parsed.url, headers.orEmpty()))
            is TorrentLink.LocalFile -> engine.read(readFile(parsed.file))
            null -> throw TorrentException(TorrentFailure.INVALID_LINK, "This is not a link to a torrent")
        }
        remember(link, torrent)
        return torrent
    }

    private fun remember(link: String, torrent: Torrent) = synchronized(remembered) {
        remembered[link] = torrent
        while (remembered.size > MAX_REMEMBERED || remembered.values.sumOf { it.content.size } > MAX_REMEMBERED_BYTES) {
            remembered.remove(remembered.keys.first())
        }
    }

    private suspend fun readFile(file: File): ByteArray = runInterruptible(Dispatchers.IO) {
        try {
            if (file.length() > MAX_TORRENT_FILE_SIZE) throw tooLarge()
            file.readBytes()
        } catch (e: IOException) {
            throw TorrentException(TorrentFailure.INVALID_TORRENT, "Can't read the file $file", e)
        }
    }

    companion object {
        private const val MAX_REMEMBERED = 16
        private const val MAX_REMEMBERED_BYTES = 32 * 1024 * 1024

        /**
         * the one of a torrent with tens of thousands of files is about 10 MB
         */
        const val MAX_TORRENT_FILE_SIZE = 20L * 1024 * 1024

        internal fun tooLarge() = TorrentException(TorrentFailure.INVALID_TORRENT, "This file is too large for a .torrent")
    }
}
