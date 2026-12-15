package com.svdatcore.datload.desktop.pages.editdownload

import com.svdatcore.datload.shared.downloaderinui.DownloaderInUiRegistry
import com.svdatcore.datload.shared.pagemanager.DownloadErrorDialogManager
import com.svdatcore.datload.shared.pages.editdownload.BaseEditDownloadComponent
import com.svdatcore.datload.shared.util.mvi.ContainsEffects
import com.svdatcore.datload.shared.util.mvi.supportEffects
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.FileIconProvider
import com.arkivanov.decompose.ComponentContext
import com.svdatcore.core.downloader.downloaditem.DownloadJobExtraConfig
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import kotlinx.coroutines.flow.*
import org.koin.core.component.KoinComponent

sealed interface EditDownloadPageEffects {
    data object BringToFront : EditDownloadPageEffects
}

class DesktopEditDownloadComponent(
    ctx: ComponentContext,
    onRequestClose: () -> Unit,
    downloadId: Long,
    acceptEdit: StateFlow<Boolean>,
    onEdited: ((IDownloadItem) -> Unit, DownloadJobExtraConfig?) -> Unit,
    downloadSystem: DownloadSystem,
    downloaderInUiRegistry: DownloaderInUiRegistry,
    iconProvider: FileIconProvider,
    downloadErrorDialogManager: DownloadErrorDialogManager,
) : BaseEditDownloadComponent(
    ctx = ctx,
    downloadSystem = downloadSystem,
    downloaderInUiRegistry = downloaderInUiRegistry,
    iconProvider = iconProvider,
    onEdited = onEdited,
    onRequestClose = onRequestClose,
    downloadId = downloadId,
    acceptEdit = acceptEdit,
    downloadErrorDialogManager = downloadErrorDialogManager,
),
    ContainsEffects<EditDownloadPageEffects> by supportEffects(),
    KoinComponent {
    fun bringToFront() {
        sendEffect(EditDownloadPageEffects.BringToFront)
    }
}
