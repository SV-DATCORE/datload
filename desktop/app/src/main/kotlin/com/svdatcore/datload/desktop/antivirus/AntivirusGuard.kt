package com.svdatcore.datload.desktop.antivirus

import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.datload.desktop.storage.DownloadToolsSettings
import com.svdatcore.datload.shared.util.ondownloadcompletion.OnDownloadCompletionAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import kotlin.time.Duration.Companion.seconds

/** @property result never [ScanResult.Clean] */
data class AntivirusAlert(val downloadId: Long, val file: File, val result: ScanResult)

/** Gives each finished download to the antivirus. */
class AntivirusGuard(
    private val settings: StateFlow<DownloadToolsSettings>,
    private val scanner: AntivirusScanner,
    private val scope: CoroutineScope,
    private val findFile: (IDownloadItem) -> File,
) : OnDownloadCompletionAction {
    private val _alerts = MutableSharedFlow<AntivirusAlert>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val alerts = _alerts.asSharedFlow()
    private val scans = MutableStateFlow(0)
    val isScanning get() = scans.value > 0

    override suspend fun onDownloadCompleted(downloadItem: IDownloadItem) {
        val settings = settings.value
        if (!settings.isAntivirusEnabled) return
        val file = findFile(downloadItem)
        scans.update { it + 1 }
        // the other downloads must not wait for the end of the scan
        scope.launch {
            val result = settings.antivirus()?.let { scanner.scan(it, file) }
                ?: ScanResult.NotScanned("no antivirus was found")
            if (result != ScanResult.Clean) _alerts.emit(AntivirusAlert(downloadItem.id, file, result))
        }.invokeOnCompletion { scans.update { it - 1 } }
    }

    /** For what would stop a scan, like shutting down the computer. */
    suspend fun awaitScans() {
        if (!settings.value.isAntivirusEnabled) return
        // the last download of a queue may not have been given yet
        delay(TIME_TO_START)
        scans.first { it == 0 }
    }

    private companion object {
        val TIME_TO_START = 2.seconds
    }
}
