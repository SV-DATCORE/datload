package com.svdatcore.datload.shared.util.extractors.linkextractor

import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.shared.downloaderinui.DownloaderInUiRegistry
import java.io.File
import java.io.IOException

/**
 * Files that the user drops on the app: each .torrent file is a download, the others are texts that contain links.
 */
class DownloadCredentialsFromFiles(
    private val downloaders: DownloaderInUiRegistry,
    private val texts: DownloadCredentialExtractor<String> = DefaultDownloadCredentialsExtractor,
) : DownloadCredentialExtractor<List<File>> {
    override fun extract(input: List<File>): List<IDownloadCredentials> {
        val torrents = input.mapNotNull { TorrentLink.parse(it.absolutePath) as? TorrentLink.LocalFile }
        if (torrents.isEmpty()) return input.firstNotNullOfOrNull(::readText)?.let(texts::extract).orEmpty()
        return torrents.map { it.file.path }.distinct().mapNotNull { path ->
            downloaders.bestMatchForThisLink(path)?.createMinimumCredentials(path)
        }
    }

    private fun readText(file: File): String? {
        if (!file.isFile || file.length() > MAX_TEXT_SIZE) return null
        return try {
            file.readText()
        } catch (_: IOException) {
            // dropping a file that can't be read does nothing
            null
        }
    }

    private companion object {
        const val MAX_TEXT_SIZE = 1024 * 1024
    }
}
