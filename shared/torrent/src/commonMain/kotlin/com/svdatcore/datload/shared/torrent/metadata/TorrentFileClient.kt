package com.svdatcore.datload.shared.torrent.metadata

import com.svdatcore.core.downloader.connection.Connection
import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okio.Buffer
import okio.buffer

/**
 * Gets the .torrent files from the websites, with the proxy and the other settings of the ordinary downloads.
 *
 * @param client can't be created before the list of the downloaders, which is needed to read the settings
 */
class TorrentFileClient(client: Lazy<HttpDownloaderClient>) {
    private val client by client

    suspend fun fetch(url: String, headers: Map<String, String>): ByteArray {
        return try {
            client.connect(HttpDownloadCredentials(link = url, headers = usable(headers)), start = null, end = null)
                .use { answer ->
                    if (!answer.responseInfo.isSuccessFul) {
                        throw unreachable("The website answered ${answer.responseInfo.statusCode}")
                    }
                    runInterruptible(Dispatchers.IO) { read(answer) }
                }
        } catch (e: IOException) {
            throw unreachable(e.message ?: "The website does not answer", e)
        } catch (e: IllegalArgumentException) {
            throw TorrentException(TorrentFailure.INVALID_LINK, "This address is not valid", e)
        }
    }

    private fun read(answer: Connection<*>): ByteArray {
        val content = Buffer()
        val source = answer.source.buffer()
        while (source.read(content, CHUNK) >= 0) {
            if (content.size > TorrentSource.MAX_TORRENT_FILE_SIZE) throw TorrentSource.tooLarge()
        }
        return content.readByteArray()
    }

    /**
     * the browser may have asked for a part of the file
     */
    private fun usable(headers: Map<String, String>): Map<String, String> {
        return headers.filterKeys { it.lowercase() !in partHeaders }
    }

    private fun unreachable(message: String, cause: Throwable? = null): TorrentException {
        return TorrentException(TorrentFailure.TORRENT_FILE_UNREACHABLE, message, cause)
    }

    private companion object {
        const val CHUNK = 64L * 1024
        val partHeaders = setOf("range", "if-range", "content-length", "connection")
    }
}
