package com.svdatcore.datload.desktop.clipboard

import com.svdatcore.core.util.DownloadLinkUtils
import com.svdatcore.core.util.torrent.TorrentLink

object CopiedLinks {
    private const val MAX_TEXT_SIZE = 100_000
    private val SPACES = Regex("\\s+")

    /**
     * The downloads in a copied text. A text with something else than links was copied for another reason.
     *
     * @param isWantedFile answers for the name of a file
     */
    fun of(text: String, isWantedFile: (String) -> Boolean): List<String> {
        if (text.length > MAX_TEXT_SIZE) return emptyList()
        val words = text.trim().split(SPACES)
        val isMadeOfLinks = words.all { DownloadLinkUtils.isValidLink(it) || isMagnet(it) }
        if (!isMadeOfLinks) return emptyList()
        return words.distinct().filter { isMagnet(it) || isFile(it, isWantedFile) }
    }

    private fun isMagnet(link: String) = TorrentLink.parse(link) is TorrentLink.Magnet

    private fun isFile(link: String, isWantedFile: (String) -> Boolean): Boolean {
        return TorrentLink.parse(link) != null || DownloadLinkUtils.extractNameFromLink(link)?.let(isWantedFile) == true
    }
}
