package com.svdatcore.datload.android.pages.enterurl

import com.svdatcore.datload.shared.downloaderinui.DownloaderInUiRegistry
import com.svdatcore.datload.shared.pages.enterurl.BaseEnterNewURLComponent
import com.arkivanov.decompose.ComponentContext
import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials

class AndroidEnterNewURLComponent(
    ctx: ComponentContext,
    config: AndroidEnterNewURLComponent.Config,
    downloaderInUiRegistry: DownloaderInUiRegistry,
    onCloseRequest: () -> Unit,
    onRequestFinished: (IDownloadCredentials) -> Unit,
) : BaseEnterNewURLComponent(
    ctx = ctx,
    config = config,
    downloaderInUiRegistry = downloaderInUiRegistry,
    onCloseRequest = onCloseRequest,
    onRequestFinished = onRequestFinished,
) {
    object Config : BaseEnterNewURLComponent.Config

    override val shouldFillWithClipboard: Boolean = false
}
