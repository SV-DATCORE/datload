package com.svdatcore.datload.desktop.window.custom.titlebar

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.svdatcore.datload.desktop.window.custom.TitlePosition
import com.svdatcore.datload.desktop.window.custom.titlebar.linux.LinuxTitleBar
import com.svdatcore.datload.desktop.window.custom.titlebar.mac.MacTitleBar
import com.svdatcore.datload.desktop.window.custom.titlebar.windows.WindowsTitleBar
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.asDesktop

interface TitleBar {
    val titleBarHeight: Dp
    val systemButtonsPosition: SystemButtonsPosition
    @Composable
    fun RenderSystemButtons(
        onRequestClose: () -> Unit,
        onRequestMinimize: (() -> Unit)?,
        onToggleMaximize: (() -> Unit)?,
    )

    @Composable
    fun RenderTitleBarContent(
        title: String,
        titlePosition: TitlePosition,
        modifier: Modifier,
        windowIcon: Painter?,
        start: (@Composable () -> Unit)?,
        end: (@Composable () -> Unit)?,
    )

    @Composable
    fun RenderTitleBar(
        modifier: Modifier,
        titleBar: TitleBar,
        title: String,
        windowIcon: Painter?,
        titlePosition: TitlePosition,
        start: (@Composable () -> Unit)?,
        end: (@Composable () -> Unit)?,
        onRequestClose: () -> Unit,
        onRequestMinimize: (() -> Unit)?,
        onRequestToggleMaximize: (() -> Unit)?,
    )

    companion object {
        val DefaultTitleBarHeigh = 32.dp
        fun getPlatformTitleBar(): TitleBar {
            return when (Platform.asDesktop()) {
                Platform.Desktop.Windows -> WindowsTitleBar
                Platform.Desktop.MacOS -> MacTitleBar
                Platform.Desktop.Linux -> LinuxTitleBar
            }
        }
    }
}

enum class SystemButtonType {
    Close,
    Minimize,
    Maximize,
}

data class SystemButtonsPosition(
    val buttons: List<SystemButtonType>,
    val isLeft: Boolean,
)
