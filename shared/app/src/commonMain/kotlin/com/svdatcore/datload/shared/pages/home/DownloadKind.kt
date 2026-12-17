package com.svdatcore.datload.shared.pages.home

import androidx.compose.ui.graphics.Color
import com.svdatcore.core.downloader.monitor.IDownloadItemState
import com.svdatcore.core.util.torrent.TorrentLink

/**
 * Broad kind of a download, used to colour its card tile.
 * Decided from the source link first (YouTube, torrent), then from the file extension.
 */
enum class DownloadKind(val color: Color) {
    YouTube(Color(0xFFA32D2D)),
    Torrent(Color(0xFF3B6D11)),
    Video(Color(0xFF993C1D)),
    Audio(Color(0xFF0F6E56)),
    Image(Color(0xFF993556)),
    Archive(Color(0xFF854F0B)),
    Application(Color(0xFF185FA5)),
    Document(Color(0xFF534AB7)),
    Other(Color(0xFF5F5E5A));

    companion object {
        private val youTubeHosts = listOf("youtube.com", "youtu.be", "googlevideo.com")

        private val byExtension: Map<String, DownloadKind> = buildMap {
            listOf("mp4", "mkv", "avi", "mov", "webm", "m4v", "flv", "wmv", "ts", "m3u8", "3gp", "mpg", "mpeg")
                .forEach { put(it, Video) }
            listOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma")
                .forEach { put(it, Audio) }
            listOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "heic", "tiff")
                .forEach { put(it, Image) }
            listOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso")
                .forEach { put(it, Archive) }
            listOf("exe", "msi", "msix", "apk", "dmg", "pkg", "deb", "rpm", "appimage")
                .forEach { put(it, Application) }
            listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "epub", "odt", "csv")
                .forEach { put(it, Document) }
        }

        fun of(item: IDownloadItemState): DownloadKind {
            if (TorrentLink.parse(item.downloadLink) != null) {
                return Torrent
            }
            val link = item.downloadLink.lowercase()
            if (youTubeHosts.any { it in link }) {
                return YouTube
            }
            val extension = item.name.substringAfterLast('.', missingDelimiterValue = "").lowercase()
            return byExtension[extension] ?: Other
        }
    }
}
