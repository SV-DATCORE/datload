package com.svdatcore.datload.desktop.actions.onevennts

import com.svdatcore.datload.shared.storage.IExtraDownloadSettingsStorage
import com.svdatcore.datload.shared.util.ondownloadcompletion.OnDownloadCompletionAction
import com.svdatcore.core.downloader.downloaditem.IDownloadItem

class CleanExtraSettingsOnDownloadFinish(
    private val storage: IExtraDownloadSettingsStorage<*>
) : OnDownloadCompletionAction {
    override suspend fun onDownloadCompleted(downloadItem: IDownloadItem) {
        storage.deleteExtraDownloadItemSettings(downloadItem.id)
    }
}
