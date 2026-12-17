package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.util.FileNameValidator
import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.edit.CanEditDownloadResult
import com.svdatcore.datload.shared.downloaderinui.edit.CanEditWarnings
import com.svdatcore.datload.shared.downloaderinui.edit.DownloadConflictDetector
import com.svdatcore.datload.shared.downloaderinui.edit.EditDownloadChecker
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadCredentials
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

class TorrentEditDownloadChecker(
    currentDownloadItem: MutableStateFlow<TorrentDownloadItem>,
    editedDownloadItem: MutableStateFlow<TorrentDownloadItem>,
    linkChecker: TorrentLinkChecker,
    conflictDetector: DownloadConflictDetector,
    scope: CoroutineScope,
) : EditDownloadChecker<TorrentDownloadItem, TorrentDownloadCredentials, TorrentResponseInfo, DownloadSize.Bytes, TorrentLinkChecker>(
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

    private fun check(current: TorrentDownloadItem, edited: TorrentDownloadItem): CanEditDownloadResult {
        return when {
            current == edited -> CanEditDownloadResult.NothingChanged
            !linkChecker.isValidCredentials(TorrentDownloadCredentials.from(edited)) -> CanEditDownloadResult.InvalidURL
            !FileNameValidator.isValidFileName(edited.name) -> CanEditDownloadResult.InvalidFileName
            edited.name != current.name && conflictDetector.checkAlreadyExists(current, edited) -> {
                CanEditDownloadResult.FileNameAlreadyExists
            }

            else -> CanEditDownloadResult.CanEdit(
                listOfNotNull(CanEditWarnings.DownloadedPartIsLost.takeIf { losesDownloadedPart(current, edited) })
            )
        }
    }

    private fun losesDownloadedPart(current: TorrentDownloadItem, edited: TorrentDownloadItem): Boolean {
        val isStarted = current.status != DownloadStatus.Completed && current.status != DownloadStatus.Added
        return isStarted && !TorrentLink.leadToSameTorrent(current.link, edited.link)
    }
}
