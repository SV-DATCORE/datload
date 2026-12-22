package com.svdatcore.datload.shared.util.siteexplorer

import com.svdatcore.core.downloader.connection.Connection
import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import com.svdatcore.core.downloader.connection.response.expectSuccess
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import com.svdatcore.datload.shared.util.useCancellable
import kotlinx.coroutines.withTimeout
import okio.Buffer
import java.nio.charset.Charset
import kotlin.time.Duration.Companion.seconds

internal sealed interface SiteContent {
    /** @property address the real one, after the redirections */
    data class Page(val address: String, val links: List<PageLink>) : SiteContent
    data class File(val address: String, val name: String?, val size: Long?) : SiteContent
}

/** Uses the same network settings as the downloads: proxy, DNS, user agent. */
internal class SitePageReader(private val client: HttpDownloaderClient) {
    suspend fun read(address: String): SiteContent = withTimeout(PAGE_TIMEOUT) {
        val credentials = HttpDownloadCredentials(link = address, headers = mapOf("Accept" to "text/html,*/*;q=0.8"))
        client.connect(credentials, null, null).useCancellable { connection ->
            val response = connection.responseInfo.expectSuccess()
            if (response.isPage) {
                val html = readStart(connection)
                SiteContent.Page(response.requestUrl, PageLinks.of(html, response.requestUrl, response.charset))
            } else {
                SiteContent.File(response.requestUrl, response.fileName, response.totalLength)
            }
        }
    }

    private fun readStart(connection: Connection<HttpResponseInfo>): ByteArray {
        val html = Buffer()
        while (html.size < MAX_PAGE_SIZE) {
            if (connection.source.read(html, READ_SIZE) == -1L) break
        }
        return html.readByteArray()
    }

    private val HttpResponseInfo.contentType get() = responseHeaders["content-type"].orEmpty()
    private val HttpResponseInfo.isPage get() = PAGE_TYPES.any { contentType.contains(it, ignoreCase = true) }

    /** @return null when the page itself has to say it */
    private val HttpResponseInfo.charset: String?
        get() = CHARSET.find(contentType)?.groupValues?.get(1)?.takeIf {
            runCatching { Charset.isSupported(it) }.getOrDefault(false)
        }

    private companion object {
        val PAGE_TIMEOUT = 30.seconds
        val PAGE_TYPES = listOf("text/html", "application/xhtml+xml")
        val CHARSET = Regex("charset\\s*=\\s*[\"']?([^\\s;\"']+)", RegexOption.IGNORE_CASE)
        const val MAX_PAGE_SIZE = 8L * 1024 * 1024
        const val READ_SIZE = 8L * 1024
    }
}
