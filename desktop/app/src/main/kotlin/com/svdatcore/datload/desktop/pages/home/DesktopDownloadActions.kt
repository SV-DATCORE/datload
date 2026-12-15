package com.svdatcore.datload.desktop.pages.home

import com.svdatcore.datload.shared.pagemanager.EditDownloadDialogManager
import com.svdatcore.datload.shared.pagemanager.FileChecksumDialogManager
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.pagemanager.DownloadDialogManager
import com.svdatcore.datload.shared.pages.home.AbstractDownloadActions
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.category.CategoryManager
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.core.downloader.monitor.IDownloadItemState
import com.svdatcore.core.downloader.queue.QueueManager
import com.svdatcore.core.util.compose.action.MenuItem
import com.svdatcore.core.util.compose.action.buildMenu
import com.svdatcore.core.util.compose.action.simpleAction
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.osfileutil.FileUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class DesktopDownloadActions(
    scope: CoroutineScope,
    downloadSystem: DownloadSystem,
    downloadDialogManager: DownloadDialogManager,
    editDownloadDialogManager: EditDownloadDialogManager,
    fileChecksumDialogManager: FileChecksumDialogManager,
    selections: StateFlow<List<IDownloadItemState>>,
    queueManager: QueueManager,
    categoryManager: CategoryManager,
    openFile: (Long) -> Unit,
    openWith: (Long) -> Unit,
    requestDelete: (List<Long>) -> Unit,
    mainItem: StateFlow<Long?>,
    requestShowQRCode: (List<Long>) -> Unit,
    private val openFolder: (Long) -> Unit,
) : AbstractDownloadActions(
    scope = scope,
    downloadSystem = downloadSystem,
    downloadDialogManager = downloadDialogManager,
    editDownloadDialogManager = editDownloadDialogManager,
    fileChecksumDialogManager = fileChecksumDialogManager,
    selections = selections,
    queueManager = queueManager,
    categoryManager = categoryManager,
    openFile = openFile,
    openWith = openWith,
    requestDelete = requestDelete,
    mainItem = mainItem,
    requestShowQR = requestShowQRCode,
) {
    val openFolderAction = simpleAction(
        title = Res.string.open_folder.asStringSource(),
        icon = MyIcons.folderOpen,
        onActionPerformed = {
            scope.launch {
                val d = defaultItem.value ?: return@launch
                openFolder(d.id)
            }
        }
    )

    val menu: List<MenuItem> = buildMenu {
        +openFileAction
        if (FileUtils.isOpenFileWithSupported) {
            +openWithAction
        }
        +openFolderAction
        +resumeAction
        +pauseAction
        separator()
        +deleteAction
        +reDownloadAction
        separator()
        +moveToQueueItems
        +moveToCategoryAction
        separator()
        subMenu(Res.string.copy.asStringSource(), MyIcons.copy) {
            +copyDownloadLinkAction
            +copyDownloadCredentialsAsJsonAction
            +copyDownloadCredentialsAsCurlAction
            +copyDownloadCredentialsAsQRAction
        }
        +editDownloadAction
        +fileChecksumAction
        +openDownloadDialogAction
    }
}
