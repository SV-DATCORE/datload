package com.svdatcore.datload.android.util.pagemanager

import android.content.Context
import android.content.Intent
import com.svdatcore.datload.android.pages.downloaderror.DownloadErrorActivity
import com.svdatcore.datload.shared.downloaderror.DownloadErrorComponent
import com.svdatcore.datload.shared.pagemanager.DownloadErrorDialogManager
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import kotlinx.serialization.json.Json

class AndroidDownloadErrorPageManager(
    private val openIntent: (Intent) -> Unit,
    private val context: Context,
    private val json: Json,
) : DownloadErrorDialogManager {
    override fun openDownloadErrorDialog(
        downloadItem: IDownloadItem,
        reason: DownloadErrorReason
    ) {
        openIntent(
            DownloadErrorActivity.createIntent(
                context,
                DownloadErrorComponent.DownloadErrorConfig(
                    downloadItem = downloadItem,
                    errorReason = reason,
                ),
                json = json,
            )
        )
    }

    override fun closeDownloadErrorDialog() {
        // this page is an activity: it closes itself
    }
}
