package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.util.FileNameValidator
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadCredentials
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadItem
import com.svdatcore.datload.desktop.youtube.link.YouTubeLink
import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.edit.CanEditDownloadResult
import com.svdatcore.datload.shared.downloaderinui.edit.CanEditWarnings
import com.svdatcore.datload.shared.downloaderinui.edit.DownloadConflictDetector
import com.svdatcore.datload.shared.downloaderinui.edit.EditDownloadChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

class YouTubeEditDownloadChecker(
    currentDownloadItem: MutableStateFlow<YouTubeDownloadItem>,
    editedDownloadItem: MutableStateFlow<YouTubeDownloadItem>,
    linkChecker: YouTubeLinkChecker,
    conflictDetector: DownloadConflictDetector,
    scope: CoroutineScope,
) : EditDownloadChecker<YouTubeDownloadItem, YouTubeDownloadCredentials, YouTubeResponseInfo, DownloadSize.Bytes, YouTubeLinkChecker>(
    currentDownloadItem = currentDownloadItem,
    editedDownloadItem = editedDownloadItem,
    linkChecker = linkChecker,
    conflictDetector = conflictDetector,
    scope = scope,
) {
    init {
        editedDownloadItem
            .onEach { _canEditResult.value = CanEditDownloadResult.Waiting }
            .launchIn(scope)
    }

    override fun check() {
        _canEditResult.value = check(currentDownloadItem.value, editedDownloadItem.value)
    }

    private fun check(current: YouTubeDownloadItem, edited: YouTubeDownloadItem): CanEditDownloadResult {
        val video = YouTubeLink.parse(edited.link)
        return when {
            current == edited -> CanEditDownloadResult.NothingChanged
            video == null -> CanEditDownloadResult.InvalidURL
            !FileNameValidator.isValidFileName(edited.name) -> CanEditDownloadResult.InvalidFileName
            edited.name != current.name && conflictDetector.checkAlreadyExists(current, edited) -> {
                CanEditDownloadResult.FileNameAlreadyExists
            }

            else -> CanEditDownloadResult.CanEdit(
                listOfNotNull(CanEditWarnings.DownloadedPartIsLost.takeIf { losesDownloadedPart(current, edited, video) })
            )
        }
    }

    private fun losesDownloadedPart(
        current: YouTubeDownloadItem,
        edited: YouTubeDownloadItem,
        video: YouTubeLink,
    ): Boolean {
        val isStarted = current.status != DownloadStatus.Completed && current.status != DownloadStatus.Added
        val isOtherVideo = YouTubeLink.parse(current.link)?.videoId != video.videoId
        return isStarted && (isOtherVideo || current.format != edited.format)
    }
}
