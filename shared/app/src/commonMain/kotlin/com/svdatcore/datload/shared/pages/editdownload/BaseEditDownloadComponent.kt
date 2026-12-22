package com.svdatcore.datload.shared.pages.editdownload

import arrow.core.identity
import com.svdatcore.datload.shared.downloaderinui.DownloaderInUiRegistry
import com.svdatcore.datload.shared.downloaderinui.TADownloaderInUI
import com.svdatcore.datload.shared.downloaderinui.edit.DownloadConflictDetector
import com.svdatcore.datload.shared.downloaderinui.edit.EditDownloadInputs
import com.svdatcore.datload.shared.pagemanager.DownloadErrorDialogManager
import com.svdatcore.datload.shared.util.BaseComponent
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.FileIconProvider
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason
import com.arkivanov.decompose.ComponentContext
import com.svdatcore.core.downloader.downloaditem.DownloadJobExtraConfig
import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

open class BaseEditDownloadComponent(
    ctx: ComponentContext,
    private val downloadErrorDialogManager: DownloadErrorDialogManager,
    private val downloaderInUiRegistry: DownloaderInUiRegistry,
    val iconProvider: FileIconProvider,
    val downloadSystem: DownloadSystem,
    val onRequestClose: () -> Unit,
    val downloadId: Long,
    val acceptEdit: StateFlow<Boolean>,
    private val onEdited: ((IDownloadItem) -> Unit, DownloadJobExtraConfig?) -> Unit,
) : BaseComponent(ctx) {

    val editDownloadInputsFlow =
        MutableStateFlow(null as EditDownloadInputs<IDownloadItem, IDownloadCredentials, *, *, *, *>?)

    private val _lastErrorReason = MutableStateFlow<DownloadErrorReason?>(null)
    val lastErrorReason = _lastErrorReason.asStateFlow()

    init {
        scope.launch {
            load(downloadId)
        }
    }

    private var downloaderInUi: TADownloaderInUI? = null
    private var pendingImport: (() -> Unit)? = null
    private val _credentialsImportedFromExternal = MutableStateFlow(false)
    val credentialsImportedFromExternal = _credentialsImportedFromExternal.asStateFlow()

    /**
     * @param onRefused the link can't replace the one of this download, for example a torrent for an ordinary file
     */
    fun importCredential(
        credentials: IDownloadCredentials,
        onImported: () -> Unit = {},
        onRefused: () -> Unit,
    ) {
        val inputs = editDownloadInputsFlow.value
        val downloader = downloaderInUi
        if (inputs == null || downloader == null) {
            pendingImport = { importCredential(credentials, onImported, onRefused) }
            return
        }
        val usableCredentials = downloader.adaptCredentials(credentials)
        if (usableCredentials == null) {
            onRefused()
            return
        }
        inputs.importCredentials(usableCredentials)
        _credentialsImportedFromExternal.value = true
        onImported()
    }

    private suspend fun load(id: Long) {
        val downloadItem = downloadSystem.getDownloadItemById(id = id)
        if (downloadItem == null) {
            onRequestClose()
            println("item with id $id not found")
            return
        }
        val downloader = downloaderInUiRegistry.getDownloaderOf(downloadItem)
        if (downloader == null) {
            onRequestClose()
            println("downloader for id $id not found")
            return
        }
        val editDownloadInputs = downloader.createEditDownloadInputs(
            currentDownloadItem = MutableStateFlow(downloadItem),
            editedDownloadItem = MutableStateFlow(downloadItem),
            conflictDetector = DownloadConflictDetector(downloadSystem),
            scope = scope,
        )
        downloaderInUi = downloader
        editDownloadInputsFlow.value = editDownloadInputs
        pendingImport?.let { import ->
            pendingImport = null
            import()
        }
        editDownloadInputs.responseResult.onEach { result ->
            _lastErrorReason.value = result?.fold(
                onSuccess = { it.unsuccessFullException },
                onFailure = ::identity
            )?.let(downloadSystem.errorMapperRegistry::getReason)
        }.launchIn(scope)
    }

    fun openDownloadErrorDialog() {
        val editedDownloadItem = editDownloadInputsFlow.value?.editedDownloadItem?.value ?: return
        val lastError = lastErrorReason.value ?: return
        downloadErrorDialogManager.openDownloadErrorDialog(
            downloadItem = editedDownloadItem,
            reason = lastError,
        )
    }

    fun onRequestEdit() {
        if (!acceptEdit.value) {
            return
        }
        editDownloadInputsFlow.value?.let { editDownloadUiChecker ->
            onEdited(editDownloadUiChecker::applyEditedItemTo, editDownloadUiChecker.downloadJobConfig.value)
        }
    }
}
