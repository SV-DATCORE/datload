package com.svdatcore.datload.shared.util.ondownloadcompletion

import com.svdatcore.core.downloader.downloaditem.IDownloadItem

interface OnDownloadCompletionAction {
    suspend fun onDownloadCompleted(downloadItem: IDownloadItem)
}
