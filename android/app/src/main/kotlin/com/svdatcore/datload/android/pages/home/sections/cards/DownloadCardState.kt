package com.svdatcore.datload.android.pages.home.sections.cards

import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.core.downloader.monitor.CompletedDownloadItemState
import com.svdatcore.core.downloader.monitor.IDownloadItemState
import com.svdatcore.core.downloader.monitor.ProcessingDownloadItemState

private const val FULL_PERCENT = 100

/** One piece of the line under the name of a download, in the order they are shown. */
internal enum class CardMeta { Size, Speed, TimeLeft, Status }

/** What a tap on a card does. */
internal enum class CardAction { Open, Pause, Resume }

internal fun cardMetaOf(item: IDownloadItemState): List<CardMeta> = when (item) {
    is CompletedDownloadItemState -> listOf(CardMeta.Status, CardMeta.Size)
    is ProcessingDownloadItemState -> when {
        item.isWaiting || item.status != DownloadJobStatus.Downloading -> listOf(CardMeta.Size, CardMeta.Status)
        item.remainingTime == null -> listOf(CardMeta.Size, CardMeta.Speed)
        else -> listOf(CardMeta.Size, CardMeta.Speed, CardMeta.TimeLeft)
    }
}

/** How full the bar of the card is, from 0 to 100, or null when nobody can tell. */
internal fun cardPercentOf(item: IDownloadItemState): Int? = when (item) {
    is CompletedDownloadItemState -> FULL_PERCENT
    is ProcessingDownloadItemState -> when (val status = item.status) {
        is DownloadJobStatus.PreparingFile -> status.percent
        else -> item.percent
    }
}

/** The size of the file in bytes or, while that is unknown, what has been downloaded so far. */
internal fun cardSizeOf(item: IDownloadItemState): Long {
    val downloaded = (item as? ProcessingDownloadItemState)?.progress ?: 0
    val isSizeUnknown = item.contentLength == IDownloadItem.LENGTH_UNKNOWN
    return if (isSizeUnknown && downloaded > 0) downloaded else item.contentLength
}

internal fun cardActionOf(item: IDownloadItemState): CardAction = when (item) {
    is CompletedDownloadItemState -> CardAction.Open
    is ProcessingDownloadItemState -> if (item.canBeResumed()) CardAction.Resume else CardAction.Pause
}
