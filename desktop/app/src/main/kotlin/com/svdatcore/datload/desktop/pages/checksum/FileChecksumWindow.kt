package com.svdatcore.datload.desktop.pages.checksum

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import com.svdatcore.datload.shared.pages.checksum.BaseFileChecksumComponent
import com.svdatcore.datload.shared.util.mvi.HandleEffects
import com.svdatcore.datload.shared.util.ui.theme.LocalUiScale
import com.svdatcore.core.util.desktop.screen.applyUiScale
import com.svdatcore.datload.resources.Res
import com.svdatcore.core.util.compose.resources.myStringResource

@Composable
fun FileChecksumWindow(
    component: AppComponent
) {
    component.openedFileChecksumDialog.collectAsState().value.child?.instance?.let {
        FileChecksumWindow(it)
    }
}

@Composable
fun FileChecksumWindow(
    component: DesktopFileChecksumComponent
) {
    val uiScale = LocalUiScale.current
    val state = rememberWindowState(
        initialBoundsProvider = WindowBoundsProvider(
            sizeProvider = WindowSizeProvider.Fixed(
                size = DpSize(900.dp, 400.dp).applyUiScale(uiScale)
            ),
            positionProvider = WindowPositionProvider.AlignedToScreenAvailableBounds(Alignment.Center)
        )
    )
    CustomWindow(
        state = state,
        onCloseRequest = component::onRequestClose,
        windowController = rememberWindowController(
            title = myStringResource(Res.string.file_checksum_page),
        ),
    ) {
        HandleEffects(component) {
            when (it) {
                is BaseFileChecksumComponent.Effects.Platform -> {
                    when (it as DesktopFileChecksumComponent.Effects) {
                        DesktopFileChecksumComponent.Effects.BringToFront -> {
                            state.requestMinimized(false)
                            window.toFront()
                        }
                    }
                }
            }
        }
        FileChecksumPage(component)
    }
}
