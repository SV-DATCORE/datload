package com.svdatcore.datload.shared.torrent.download

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.util.torrent.TorrentLink

/**
 * What an edition of a download means for its files.
 */
internal class TorrentChange(
    previous: TorrentDownloadItem,
    updated: TorrentDownloadItem,
    downloadManager: DownloadManager,
) {
    val isAnotherTorrent = !TorrentLink.leadToSameTorrent(updated.link, previous.link)
    val isSelectionChanged = updated.selectedFiles != previous.selectedFiles
    val isMoved =
        downloadManager.calculateOutputFile(updated) != downloadManager.calculateOutputFile(previous)
    val needsRestart = updated.link != previous.link || isSelectionChanged || isMoved
}
