package com.svdatcore.datload.desktop.pages.addDownload.multiple

import com.svdatcore.datload.shared.ui.widget.table.customtable.TableState
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.desktop.repository.AppRepository
import com.svdatcore.datload.shared.downloaderinui.DownloaderInUiRegistry
import com.svdatcore.datload.shared.pagemanager.CategoryDialogManager
import com.svdatcore.datload.shared.pages.adddownload.multiple.BaseAddMultiDownloadComponent
import com.svdatcore.datload.shared.pages.adddownload.multiple.OnRequestAddMultipleItem
import com.svdatcore.datload.shared.pages.adddownload.multiple.OnRequestDownloadMultipleItem
import com.svdatcore.datload.shared.storage.ILastSavedLocationsStorage
import com.svdatcore.datload.shared.storage.ISelectQueueStorage
import com.svdatcore.datload.shared.util.FileIconProvider
import com.svdatcore.datload.shared.util.category.CategoryManager
import com.svdatcore.datload.shared.util.perhostsettings.PerHostSettingsManager
import com.arkivanov.decompose.ComponentContext
import com.svdatcore.core.downloader.queue.QueueManager

class DesktopAddMultiDownloadComponent(
    ctx: ComponentContext,
    id: String,
    onRequestClose: () -> Unit,
    onRequestAddMultipleItem: OnRequestAddMultipleItem,
    onRequestDownloadMultipleItem: OnRequestDownloadMultipleItem,
    private val categoryDialogManager: CategoryDialogManager,
    lastSavedLocationsStorage: ILastSavedLocationsStorage,
    selectQueueStorage: ISelectQueueStorage,
    perHostSettingsManager: PerHostSettingsManager, downloadSystem: DownloadSystem,
    fileIconProvider: FileIconProvider,
    appRepository: AppRepository,
    downloaderInUiRegistry: DownloaderInUiRegistry,
    queueManager: QueueManager,
    categoryManager: CategoryManager,
) : BaseAddMultiDownloadComponent(
    ctx = ctx,
    id = id,
    lastSavedLocationsStorage = lastSavedLocationsStorage,
    selectQueueStorage = selectQueueStorage,
    onRequestAddMultipleItem = onRequestAddMultipleItem,
    onRequestDownloadMultipleItem = onRequestDownloadMultipleItem,
    onRequestClose = onRequestClose,
    perHostSettingsManager = perHostSettingsManager,
    downloadSystem = downloadSystem,
    appRepository = appRepository,
    fileIconProvider = fileIconProvider,
    downloaderInUiRegistry = downloaderInUiRegistry,
    queueManager = queueManager,
    categoryManager = categoryManager,
) {
    override fun getCategoryPageManager(): CategoryDialogManager {
        return categoryDialogManager
    }
    val tableState = TableState(
        cells = AddMultiItemTableCells.all(),
        forceVisibleCells = listOf(
            AddMultiItemTableCells.Check,
            AddMultiItemTableCells.Name,
        )
    )
}

