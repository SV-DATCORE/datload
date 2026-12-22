package com.svdatcore.datload.desktop.pages.tools

import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs
import com.svdatcore.core.util.logger.appLogger
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.downloaderinui.DownloaderInUiRegistry
import com.svdatcore.datload.shared.pagemanager.AddDownloadDialogManager
import com.svdatcore.datload.shared.pagemanager.NotificationSender
import com.svdatcore.datload.shared.pages.adddownload.AddDownloadCredentialsInUiProps
import com.svdatcore.datload.shared.pages.adddownload.ImportOptions
import com.svdatcore.datload.shared.ui.widget.NotificationType
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.downloadlist.DownloadListFormat
import com.svdatcore.datload.shared.util.downloadlist.ListedDownload
import com.svdatcore.datload.shared.util.siteexplorer.comingFrom
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.dialogs.openFileSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDate

/** Saves the list of the downloads in a file, and adds the downloads of such a file. */
class DownloadListTransfer(
    private val downloadSystem: DownloadSystem,
    private val downloaderInUiRegistry: DownloaderInUiRegistry,
    private val addDownloadDialogManager: AddDownloadDialogManager,
    private val notificationSender: NotificationSender,
) {
    suspend fun export() {
        val downloads = downloadSystem.getDownloadItemsBy { true }
        val file = FileKit.openFileSaver(
            suggestedName = "datload-${LocalDate.now()}",
            extension = DownloadListFormat.EXTENSION,
            dialogSettings = FileKitDialogSettings(title = Res.string.download_list_export.asStringSource().getString()),
        )?.file ?: return
        try {
            withContext(Dispatchers.IO) { file.writeText(DownloadListFormat.write(downloads)) }
        } catch (e: IOException) {
            appLogger.e("the list of the downloads can't be written", e)
            return notify(Res.string.download_list_not_written.asStringSource(), NotificationType.Error)
        }
        val written = downloads.count(DownloadListFormat::canBeWritten)
        val exported = Res.string.download_list_exported.asStringSourceWithARgs(
            Res.string.download_list_exported_createArgs(count = "$written", file = file.name)
        )
        if (written == downloads.size) return notify(exported, NotificationType.Success)
        val leftOut = Res.string.download_list_left_out.asStringSourceWithARgs(
            Res.string.download_list_left_out_createArgs(count = "${downloads.size - written}")
        )
        notify(StringSource.CombinedStringSource(listOf(exported, leftOut), "\n"), NotificationType.Warning)
    }

    suspend fun import() {
        val file = FileKit.openFilePicker(
            type = FileKitType.File(DownloadListFormat.READ_EXTENSIONS),
            dialogSettings = FileKitDialogSettings(title = Res.string.download_list_import.asStringSource().getString()),
        )?.file ?: return
        val downloads = withContext(Dispatchers.IO) { read(file) }.mapNotNull(::toCredentials)
        if (downloads.isEmpty()) {
            return notify(Res.string.download_list_empty.asStringSource(), NotificationType.Warning)
        }
        addDownloadDialogManager.openAddDownloadDialog(downloads, ImportOptions(isAlreadyChosen = true))
    }

    private fun read(file: File): List<ListedDownload> = try {
        if (file.length() > MAX_SIZE) emptyList() else DownloadListFormat.read(file.readText())
    } catch (e: IOException) {
        appLogger.e("the list of the downloads can't be read", e)
        emptyList()
    }

    private fun toCredentials(download: ListedDownload): AddDownloadCredentialsInUiProps? {
        val credentials = downloaderInUiRegistry.bestMatchForThisLink(download.link)
            ?.createMinimumCredentials(download.link) ?: return null
        return AddDownloadCredentialsInUiProps(
            credentials = download.page?.let(credentials::comingFrom) ?: credentials,
            extraConfig = AddDownloadCredentialsInUiProps.Configs(suggestedName = download.name),
        )
    }

    private fun notify(description: StringSource, type: NotificationType) = notificationSender.sendNotification(
        tag = "downloadList",
        title = Res.string.download_list.asStringSource(),
        description = description,
        type = type,
    )

    private companion object {
        const val MAX_SIZE = 50L * 1024 * 1024
    }
}
