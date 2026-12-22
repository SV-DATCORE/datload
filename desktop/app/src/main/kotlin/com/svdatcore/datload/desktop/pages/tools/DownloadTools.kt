package com.svdatcore.datload.desktop.pages.tools

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.router.slot.SlotNavigation
import com.arkivanov.decompose.router.slot.activate
import com.arkivanov.decompose.router.slot.childSlot
import com.arkivanov.decompose.router.slot.dismiss
import com.svdatcore.core.downloader.downloaditem.contexts.RemovedBy
import com.svdatcore.core.downloader.downloaditem.contexts.User
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs
import com.svdatcore.datload.desktop.antivirus.AntivirusAlert
import com.svdatcore.datload.desktop.antivirus.AntivirusGuard
import com.svdatcore.datload.desktop.antivirus.ScanResult
import com.svdatcore.datload.desktop.antivirus.deleteThreat
import com.svdatcore.datload.desktop.clipboard.ClipboardWatcher
import com.svdatcore.datload.desktop.ui.widget.MessageDialogAction
import com.svdatcore.datload.desktop.ui.widget.MessageDialogModel
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.downloaderinui.DownloaderInUiRegistry
import com.svdatcore.datload.shared.pagemanager.AddDownloadDialogManager
import com.svdatcore.datload.shared.pagemanager.NotificationSender
import com.svdatcore.datload.shared.pages.adddownload.AddDownloadCredentialsInUiProps
import com.svdatcore.datload.shared.pages.adddownload.ImportOptions
import com.svdatcore.datload.shared.pages.siteexplorer.SiteExplorerComponent
import com.svdatcore.datload.shared.torrent.download.TorrentOutput
import com.svdatcore.datload.shared.torrent.download.TorrentWorkFolder
import com.svdatcore.datload.shared.ui.widget.MessageDialogType
import com.svdatcore.datload.shared.ui.widget.NotificationType
import com.svdatcore.datload.shared.util.BaseComponent
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.category.CategoryManager
import com.svdatcore.datload.shared.util.siteexplorer.SiteExplorer
import com.svdatcore.datload.shared.util.siteexplorer.SiteFile
import com.svdatcore.datload.shared.util.siteexplorer.comingFrom
import com.svdatcore.datload.shared.pages.zippreview.ZipPreviewComponent
import com.svdatcore.datload.shared.pages.zippreview.ZipPreviewRequest
import com.svdatcore.datload.shared.util.subscribeAsStateFlow
import com.svdatcore.datload.shared.util.zip.RemoteZip
import com.svdatcore.datload.shared.util.zip.ZipException
import com.svdatcore.datload.shared.util.zip.ZipFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.File

/** The tools around the downloads: site explorer, ZIP preview, copied links, antivirus and list of the downloads. */
class DownloadTools(
    ctx: ComponentContext,
    private val addDownloadDialogManager: AddDownloadDialogManager,
    private val notificationSender: NotificationSender,
    private val showDialog: (MessageDialogModel) -> Unit,
) : BaseComponent(ctx.childContext("downloadTools")), KoinComponent {
    private val siteExplorer: SiteExplorer by inject()
    private val remoteZip: RemoteZip by inject()
    private val categoryManager: CategoryManager by inject()
    private val downloaderInUiRegistry: DownloaderInUiRegistry by inject()
    private val downloadSystem: DownloadSystem by inject()

    private val clipboardWatcher: ClipboardWatcher by inject()
    private val antivirusGuard: AntivirusGuard by inject()
    private val listTransfer by lazy {
        DownloadListTransfer(downloadSystem, downloaderInUiRegistry, addDownloadDialogManager, notificationSender)
    }

    init {
        clipboardWatcher.copiedLinks.onEach(::addCopiedLinks).launchIn(scope)
        antivirusGuard.alerts.onEach(::warnAbout).launchIn(scope)
    }

    private val siteExplorerNavigation = SlotNavigation<Unit>()
    val siteExplorerSlot = childSlot(
        source = siteExplorerNavigation,
        serializer = null,
        key = "siteExplorer",
        childFactory = { _: Unit, ctx: ComponentContext ->
            SiteExplorerComponent(
                ctx = ctx,
                explorer = siteExplorer,
                getCategories = categoryManager::getCategories,
                onDownloadRequested = ::downloadFilesOfSite,
                onClose = { scope.launch { siteExplorerNavigation.dismiss() } },
            )
        },
    ).subscribeAsStateFlow()

    private val zipPreviewNavigation = SlotNavigation<ZipPreviewRequest>()
    val zipPreviewSlot = childSlot(
        source = zipPreviewNavigation,
        serializer = null,
        key = "zipPreview",
        childFactory = { request: ZipPreviewRequest, ctx: ComponentContext ->
            ZipPreviewComponent(
                ctx = ctx,
                zip = remoteZip,
                request = request,
                onClose = { scope.launch { zipPreviewNavigation.dismiss() } },
            )
        },
    ).subscribeAsStateFlow()

    fun openZipPreview(request: ZipPreviewRequest) {
        scope.launch { zipPreviewNavigation.activate(request) }
    }

    fun openSiteExplorer() {
        scope.launch {
            siteExplorerSlot.value.child?.instance?.bringToFront() ?: siteExplorerNavigation.activate(Unit)
        }
    }

    fun exportList() {
        scope.launch { listTransfer.export() }
    }

    fun importList() {
        scope.launch { listTransfer.import() }
    }

    fun describeFailure(failure: Throwable): StringSource {
        return downloadSystem.errorMapperRegistry.getReason(failure)?.title?.asStringSource()
            ?: Res.string.site_explorer_unreachable.asStringSource()
    }

    fun describeZipFailure(failure: Throwable): StringSource = when ((failure as? ZipException)?.failure) {
        ZipFailure.NOT_A_ZIP -> Res.string.zip_preview_not_a_zip.asStringSource()
        ZipFailure.NO_PARTIAL_DOWNLOAD -> Res.string.zip_preview_no_partial_download.asStringSource()
        ZipFailure.TOO_MANY_FILES -> Res.string.zip_preview_too_many_files.asStringSource()
        null -> describeFailure(failure)
    }

    private fun addCopiedLinks(links: List<String>) {
        val credentials = links.mapNotNull {
            downloaderInUiRegistry.bestMatchForThisLink(it)?.createMinimumCredentials(it)
        }
        if (credentials.isEmpty()) return
        addDownloadDialogManager.openAddDownloadDialog(credentials.map { AddDownloadCredentialsInUiProps(it) })
    }

    private fun warnAbout(alert: AntivirusAlert) {
        val file = alert.file.name
        when (val result = alert.result) {
            ScanResult.Clean -> Unit
            is ScanResult.Threat -> showDialog(
                MessageDialogModel(
                    title = Res.string.antivirus_threat.asStringSource(),
                    description = Res.string.antivirus_threat_description.asStringSourceWithARgs(
                        Res.string.antivirus_threat_description_createArgs(file = file, threat = result.name ?: "?")
                    ),
                    type = MessageDialogType.Error,
                    action = MessageDialogAction(Res.string.delete.asStringSource()) {
                        scope.launch { deleteFileOf(alert) }
                    },
                )
            )

            is ScanResult.NotScanned -> notificationSender.sendNotification(
                tag = "antivirus",
                title = Res.string.antivirus_not_scanned.asStringSource(),
                description = "$file (${result.reason})".asStringSource(),
                type = NotificationType.Warning,
            )
        }
    }

    private suspend fun deleteFileOf(alert: AntivirusAlert) {
        val isDeleted = deleteThreat(filesOf(alert)) {
            downloadSystem.removeDownload(alert.downloadId, alsoRemoveFile = true, RemovedBy(User))
        }
        if (isDeleted) return
        notificationSender.sendNotification(
            tag = "antivirus",
            title = Res.string.antivirus_threat_not_deleted.asStringSource(),
            description = alert.file.path.asStringSource(),
            type = NotificationType.Error,
        )
    }

    private suspend fun filesOf(alert: AntivirusAlert): List<File>? = withContext(Dispatchers.IO) {
        if (!alert.file.isDirectory) return@withContext listOf(alert.file)
        val torrent = TorrentWorkFolder.of(downloadSystem.downloadManager, alert.downloadId)
        TorrentOutput(alert.file, torrent.readMetadata()).getFiles()
    }

    private fun downloadFilesOfSite(files: List<SiteFile>) {
        val credentials = files.mapNotNull { file ->
            downloaderInUiRegistry.bestMatchForThisLink(file.link)
                ?.createMinimumCredentials(file.link)
                ?.comingFrom(file.page)
        }
        addDownloadDialogManager.openAddDownloadDialog(
            links = credentials.map { AddDownloadCredentialsInUiProps(it) },
            importOptions = ImportOptions(isAlreadyChosen = true),
        )
    }
}
