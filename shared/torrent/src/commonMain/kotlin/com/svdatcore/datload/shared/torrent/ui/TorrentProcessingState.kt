package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.downloader.monitor.DurationBasedProcessingDownloadItemState
import com.svdatcore.core.downloader.monitor.ProcessingDownloadItemFactoryInputs
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadJob

internal object TorrentProcessingState {
    fun create(props: ProcessingDownloadItemFactoryInputs<TorrentDownloadJob>): DurationBasedProcessingDownloadItemState {
        val job = props.downloadJob
        val item = job.downloadItem
        val received = job.getDownloadedSize()
        return DurationBasedProcessingDownloadItemState(
            id = job.id,
            folder = item.folder,
            name = item.name,
            downloadLink = item.link,
            contentLength = item.contentLength,
            saveLocation = item.name,
            dateAdded = item.dateAdded,
            startTime = item.startTime ?: 0,
            completeTime = item.completeTime ?: 0,
            status = job.status.value,
            speed = props.speed,
            // the engine decides how the files are split
            parts = emptyList(),
            supportResume = true,
            optimisticLength = item.contentLength,
            duration = null,
            progress = received,
            percent = percent(received, item.contentLength),
            isWaiting = props.isWaiting,
            peers = job.peers.value,
        )
    }

    private fun percent(received: Long, total: Long): Int {
        if (total <= 0) return 0
        return (received * 100 / total).toInt().coerceIn(0, 100)
    }
}
