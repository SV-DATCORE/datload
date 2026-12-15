package com.svdatcore.datload.desktop.pages.batchdownload

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.v2.WindowBoundsProvider
import androidx.compose.ui.window.v2.WindowPositionProvider
import androidx.compose.ui.window.v2.WindowSizeProvider
import androidx.compose.ui.window.v2.rememberWindowState
import com.svdatcore.datload.desktop.AppComponent
import com.svdatcore.datload.desktop.window.custom.CustomWindow
import com.svdatcore.datload.desktop.window.custom.rememberWindowController
import com.svdatcore.datload.shared.pages.batchdownload.BaseBatchDownloadComponent
import com.svdatcore.datload.shared.util.mvi.HandleEffects
import com.svdatcore.datload.shared.util.rememberChild
import com.svdatcore.datload.shared.util.ui.theme.LocalUiScale
import com.svdatcore.core.util.desktop.screen.applyUiScale
import com.svdatcore.datload.resources.Res
import com.svdatcore.core.util.compose.resources.myStringResource

@Composable
fun BatchDownloadWindow(appComponent: AppComponent) {
    appComponent.batchDownloadSlot.rememberChild()?.let {
        BatchDownloadWindow(it)
    }
}

@Composable
private fun BatchDownloadWindow(desktopBatchDownloadComponent: DesktopBatchDownloadComponent) {
    CustomWindow(
        state = rememberWindowState(
            initialBoundsProvider = WindowBoundsProvider(
                sizeProvider = WindowSizeProvider.Fixed(
                    size = DpSize(500.dp, 420.dp)
                        .applyUiScale(LocalUiScale.current),
                ),
                positionProvider = WindowPositionProvider.AlignedToScreenAvailableBounds(Alignment.Center)
            )
        ),
        onCloseRequest = desktopBatchDownloadComponent.onClose,
        windowController = rememberWindowController(
            title = myStringResource(Res.string.batch_download),
        ),
    ) {
        HandleEffects(desktopBatchDownloadComponent) {
            when (it) {
                DesktopBatchDownloadComponent.Effects.BringToFront -> window.toFront()
                is BaseBatchDownloadComponent.Effects.PlatformEffects -> {
                    //
                }
            }
        }
        BatchDownload(desktopBatchDownloadComponent)
    }
}
