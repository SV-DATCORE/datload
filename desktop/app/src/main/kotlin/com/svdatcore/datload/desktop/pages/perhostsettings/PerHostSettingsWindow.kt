package com.svdatcore.datload.desktop.pages.perhostsettings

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
import com.svdatcore.datload.shared.pages.perhostsettings.BasePerHostSettingsComponent
import com.svdatcore.datload.shared.util.mvi.HandleEffects
import com.svdatcore.datload.shared.util.rememberChild
import com.svdatcore.datload.shared.util.ui.theme.LocalUiScale
import com.svdatcore.core.util.desktop.screen.applyUiScale
import com.svdatcore.datload.resources.Res
import com.svdatcore.core.util.compose.resources.myStringResource

@Composable
fun PerHostSettingsWindow(
    appComponent: AppComponent
) {
    val component = appComponent.perHostSettingsSlot.rememberChild()
    if (component != null) {
        val windowState = rememberWindowState(
            initialBoundsProvider = WindowBoundsProvider(
                sizeProvider = WindowSizeProvider.Fixed(
                    DpSize(
                        600.dp,
                        400.dp,
                    )
                        .applyUiScale(LocalUiScale.current)
                ),
                positionProvider = WindowPositionProvider.AlignedToScreenAvailableBounds(Alignment.Center)
            )
        )
        CustomWindow(
            state = windowState,
            onCloseRequest = appComponent::closePerHostSettings,
            windowController = rememberWindowController(
                title = myStringResource(Res.string.settings_per_host_settings),
            ),
        ) {
            HandleEffects(component) {
                when (it) {
                    is BasePerHostSettingsComponent.Effects.Platform -> {
                        when (it as DesktopPerHostSettingsComponent.Effects) {
                            DesktopPerHostSettingsComponent.Effects.BringToFront -> {
                                windowState.requestMinimized(false)
                                window.toFront()
                            }
                        }
                    }
                }
            }
            PerHostSettingsPage(component)
        }
    }
}
