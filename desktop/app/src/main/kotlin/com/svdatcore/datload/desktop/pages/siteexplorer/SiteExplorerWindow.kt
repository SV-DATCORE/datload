package com.svdatcore.datload.desktop.pages.siteexplorer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.v2.WindowBoundsProvider
import androidx.compose.ui.window.v2.WindowPositionProvider
import androidx.compose.ui.window.v2.WindowSizeProvider
import androidx.compose.ui.window.v2.rememberWindowState
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.core.util.desktop.screen.applyUiScale
import com.svdatcore.datload.desktop.AppComponent
import com.svdatcore.datload.desktop.window.custom.CustomWindow
import com.svdatcore.datload.desktop.window.custom.rememberWindowController
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.pages.siteexplorer.SiteExplorerComponent
import com.svdatcore.datload.shared.util.mvi.HandleEffects
import com.svdatcore.datload.shared.util.rememberChild
import com.svdatcore.datload.shared.util.ui.theme.LocalUiScale

@Composable
fun SiteExplorerWindow(appComponent: AppComponent) {
    val component = appComponent.tools.siteExplorerSlot.rememberChild() ?: return
    CustomWindow(
        state = rememberWindowState(
            initialBoundsProvider = WindowBoundsProvider(
                sizeProvider = WindowSizeProvider.Fixed(DpSize(780.dp, 600.dp).applyUiScale(LocalUiScale.current)),
                positionProvider = WindowPositionProvider.AlignedToScreenAvailableBounds(Alignment.Center)
            )
        ),
        onCloseRequest = component.onClose,
        windowController = rememberWindowController(title = myStringResource(Res.string.site_explorer)),
    ) {
        HandleEffects(component) {
            when (it) {
                SiteExplorerComponent.Effects.BringToFront -> window.toFront()
            }
        }
        SiteExplorerPage(component, describeFailure = appComponent.tools::describeFailure)
    }
}
