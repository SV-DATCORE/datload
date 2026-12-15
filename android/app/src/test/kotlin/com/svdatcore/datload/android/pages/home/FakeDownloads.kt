package com.svdatcore.datload.android.pages.home

import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.monitor.CompletedDownloadItemState
import com.svdatcore.core.downloader.monitor.RangeBasedProcessingDownloadItemState
import com.svdatcore.core.downloader.monitor.UiRangedPart
import com.svdatcore.core.downloader.part.PartDownloadStatus
import kotlin.coroutines.cancellation.CancellationException

internal const val MEBIBYTE = 1024L * 1024L
internal const val GIBIBYTE = 1024L * MEBIBYTE

internal val pausedByUser = DownloadJobStatus.Canceled(CancellationException("paused"))
internal val brokenByNetwork = DownloadJobStatus.Canceled(IllegalStateException("no network"))

internal fun finishedDownload(
    id: Long = 1,
    name: String = "file.mkv",
    link: String = "https://site.example/file",
    size: Long = 312 * MEBIBYTE,
    dateAdded: Long = 0,
) = CompletedDownloadItemState(
    id = id,
    folder = "/downloads",
    name = name,
    downloadLink = link,
    contentLength = size,
    saveLocation = name,
    dateAdded = dateAdded,
    startTime = 0,
    completeTime = 0,
)

internal fun unfinishedDownload(
    status: DownloadJobStatus,
    id: Long = 1,
    name: String = "file.mkv",
    link: String = "https://site.example/file",
    size: Long = 100 * MEBIBYTE,
    downloaded: Long = 0,
    speed: Long = 0,
    supportResume: Boolean? = true,
    isWaiting: Boolean = false,
    dateAdded: Long = 0,
) = RangeBasedProcessingDownloadItemState(
    id = id,
    folder = "/downloads",
    name = name,
    downloadLink = link,
    contentLength = size,
    saveLocation = name,
    dateAdded = dateAdded,
    startTime = 0,
    completeTime = 0,
    status = status,
    speed = speed,
    parts = listOf(
        UiRangedPart(
            id = 0,
            status = PartDownloadStatus.ReceivingData,
            howMuchProceed = downloaded,
            percent = null,
            length = null,
            partSpace = 1f,
        )
    ),
    supportResume = supportResume,
    isWaiting = isWaiting,
)
