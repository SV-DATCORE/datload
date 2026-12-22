package com.svdatcore.datload.shared.util.downloadlist

import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.core.util.DownloadLinkUtils
import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.shared.util.extractors.linkextractor.StringUrlExtractor
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** @property page where the link was found */
@Serializable
data class ListedDownload(
    val link: String,
    val name: String? = null,
    val page: String? = null,
)

@Serializable
private data class DownloadList(
    val downloads: List<ListedDownload>,
    val version: Int = 1,
)

/**
 * The file of the exported downloads, made to be kept or given: no password, cookie, header nor place on this computer
 * goes in it.
 */
object DownloadListFormat {
    const val EXTENSION = "json"

    /** [read] also understands texts with links, and the lists that Internet Download Manager exports */
    val READ_EXTENSIONS = setOf(EXTENSION, "txt", "ef2")

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = true
    }
    private val ACCOUNT = Regex("^([a-z][a-z0-9+.-]*://)[^/?#]*@", RegexOption.IGNORE_CASE)

    /** The path of a `.torrent` file has the name of the user in it, and leads to nothing on another computer. */
    fun canBeWritten(download: IDownloadItem): Boolean = TorrentLink.parse(download.link) !is TorrentLink.LocalFile

    /** Only writes the downloads for which [canBeWritten] is true. */
    fun write(downloads: List<IDownloadItem>): String = json.encodeToString(
        DownloadList(
            downloads.filter(::canBeWritten).map {
                ListedDownload(
                    link = it.link.withoutAccount(),
                    name = it.name.takeIf(String::isNotBlank),
                    // a page saved on this computer has a path too
                    page = it.downloadPage?.takeIf(DownloadLinkUtils::isValidLink)?.withoutAccount(),
                )
            }
        )
    )

    /** @return an empty list when there is no download in it */
    fun read(text: String): List<ListedDownload> {
        val content = text.removePrefix("\uFEFF").trim()
        val downloads = when {
            content.startsWith("{") -> readList(content)
            content.startsWith("<") -> readIdmList(content)
            else -> null
        } ?: StringUrlExtractor.extract(content).map(::ListedDownload)
        // a received list must not lead to the files of another computer, like a text
        return downloads.filter { StringUrlExtractor.extract(it.link) == listOf(it.link) }.distinctBy { it.link }
    }

    private fun readList(content: String): List<ListedDownload>? = try {
        json.decodeFromString<DownloadList>(content).downloads
    } catch (_: SerializationException) {
        null
    }

    /**
     * Each download is between a line `<` and a line `>`: its link, then lines like `referer: https://…`.
     * The other addresses of these lines are not downloads.
     */
    private fun readIdmList(content: String): List<ListedDownload>? {
        val lines = content.lines().map(String::trim)
        return lines.withIndex().filter { it.value == "<" }.mapNotNull { (start, _) ->
            val block = lines.drop(start + 1).takeWhile { it != ">" }
            val link = block.firstOrNull()?.let(StringUrlExtractor::extract)?.firstOrNull() ?: return@mapNotNull null
            val page = block.firstOrNull { it.startsWith(REFERER, ignoreCase = true) }?.drop(REFERER.length)?.trim()
            ListedDownload(link, page = page?.takeIf(String::isNotEmpty))
        }.takeIf { it.isNotEmpty() }
    }

    private fun String.withoutAccount() = replace(ACCOUNT, "$1")

    private const val REFERER = "referer:"
}
