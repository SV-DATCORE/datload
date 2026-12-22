package com.svdatcore.datload.shared.util.extractors.linkextractor

import com.svdatcore.core.util.DownloadLinkUtils
import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.shared.util.extractors.Extractor

object StringUrlExtractor : Extractor<String, List<String>> {
    /**
     * magnet links come first: the addresses they contain are not downloads
     */
    private val linkRegex by lazy {
        Regex(
            """\bmagnet:\?[^\s"'<>()]+|\b(https?|ftp|file)://[-a-zA-Z0-9+&@#/%?=~_|!:,.;]*[-a-zA-Z0-9+&@#/%=~_|]""",
            RegexOption.IGNORE_CASE,
        )
    }

    override fun extract(input: String): List<String> {
        // maybe each line is a link
        val linksInEachLines = byEachLine(input)
        if (linksInEachLines.isNotEmpty()) {
            return linksInEachLines
        }
        // try to find links by regex
        return byRegex(input)
    }

    private fun byEachLine(input: String): List<String> {
        return input
            .lineSequence()
            // Windows puts quotes around the path of a copied file
            .map { it.trim().removeSurrounding("\"") }
            .filter(::isDownloadLink)
            .toList()
    }

    private fun byRegex(input: String): List<String> {
        return linkRegex.findAll(input)
            .map { it.value }
            .filter(::isDownloadLink)
            .toList()
    }

    private fun isDownloadLink(link: String): Boolean {
        return DownloadLinkUtils.isValidLink(link) || when (val torrent = TorrentLink.parse(link)) {
            is TorrentLink.Magnet -> true
            is TorrentLink.LocalFile -> !torrent.isOnNetwork
            is TorrentLink.Web, null -> false
        }
    }
}
