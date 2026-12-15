package com.svdatcore.datload.desktop.ui.widget

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import dev.nucleusframework.tray.menu.ComposableTrayMenuScope
import dev.nucleusframework.tray.Tray
import com.svdatcore.core.util.compose.IconSource
import com.svdatcore.core.util.compose.action.MenuItem
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.asDesktop
import com.svdatcore.core.util.platform.isWindows

@Composable
fun Tray(
    icon: IconSource,
    tooltip: String,
    primaryAction: () -> Unit,
    menu: List<MenuItem>,
    // used instead of `icon` where the system paints the tray icon in a single colour
    monochromeIcon: ImageVector? = null,
) {
    val menuContent: @Composable ComposableTrayMenuScope.() -> Unit = {
        MenuContent(menu)
    }
    val shouldBeMonochrome = when (Platform.asDesktop()) {
        Platform.Desktop.MacOS -> true
        Platform.Desktop.Linux -> false
        Platform.Desktop.Windows -> false
    }
    val monochromeVector = monochromeIcon ?: (icon as? IconSource.VectorIconSource)?.value
    if (shouldBeMonochrome && monochromeVector != null) {
        // for tray icon the library automatically converts the ImageVector to monochrome
        // we want this behavior only for macOS
        Tray(
            icon = monochromeVector,
            tooltip = tooltip,
            primaryAction = primaryAction,
            menuContent = menuContent,
        )
    } else {
        Tray(
            icon = icon.rememberPainter(),
            tooltip = tooltip,
            primaryAction = primaryAction,
            menuContent = menuContent
        )
    }
}

@Composable
private fun ComposableTrayMenuScope.renderTrayItem(item: MenuItem) {
    when (item) {
        is MenuItem.ToggleableItem -> {
            RenderTrayToggleableItem(item)
        }

        is MenuItem.SingleItem -> {
            RenderTraySingleItem(item)
        }

        is MenuItem.SubMenu -> {
            RenderTraySubMenu(item)
        }

        MenuItem.Separator -> Divider()
    }
}

@Composable
private fun ComposableTrayMenuScope.RenderTraySingleItem(item: MenuItem.SingleItem) {
    val title = item.title.collectAsState().value.rememberString()
    val isEnabled by item.isEnabled.collectAsState()
    val iconSource = item.icon.collectAsState().value
    val onClick = item::invoke
    when (iconSource) {
        is IconSource.VectorIconSource -> Item(
            label = title,
            isEnabled = isEnabled,
            onClick = onClick,
            icon = iconSource.value,
        )

        is IconSource.PainterIconSource -> Item(
            label = title,
            isEnabled = isEnabled,
            onClick = onClick,
            icon = iconSource.value,
        )

        null -> Item(
            label = title,
            isEnabled = isEnabled,
            onClick = onClick,
        )
    }
}

@Composable
private fun ComposableTrayMenuScope.RenderTrayToggleableItem(item: MenuItem.ToggleableItem) {
    val title = item.title.collectAsState().value.rememberString()
    val isEnabled by item.isEnabled.collectAsState()
    val iconSource = if (Platform.isWindows()) {
        // on Windows icons not supported
        null
    } else {
        item.icon.collectAsState().value
    }
    val isToggled = item.isToggled.collectAsState().value
    val onClick = item::invoke
    when (iconSource) {
        is IconSource.VectorIconSource -> Item(
            label = title,
            isEnabled = isEnabled,
            onClick = onClick,
            icon = iconSource.value,
        )

        is IconSource.PainterIconSource -> Item(
            label = title,
            isEnabled = isEnabled,
            onClick = onClick,
            icon = iconSource.value,
        )

        null -> CheckableItem(
            label = title,
            isEnabled = isEnabled,
            checked = isToggled,
            onCheckedChange = {
                onClick()
            }
        )
    }
}

@Composable
private fun ComposableTrayMenuScope.MenuContent(menu: List<MenuItem>) {
    for (item in menu) {
        renderTrayItem(item)
    }
}

@Composable
private fun ComposableTrayMenuScope.RenderTraySubMenu(submenu: MenuItem.SubMenu) {
    val title = submenu.title.collectAsState().value.rememberString()
    val isEnabled by submenu.isEnabled.collectAsState()
    val iconSource = submenu.icon.collectAsState().value
    val menu = submenu.items.collectAsState().value
    val submenuContent: @Composable ComposableTrayMenuScope.() -> Unit = {
        MenuContent(menu)
    }
    when (iconSource) {
        is IconSource.PainterIconSource -> {
            SubMenu(
                label = title,
                isEnabled = isEnabled,
                submenuContent = submenuContent,
                icon = iconSource.value,
            )
        }

        is IconSource.VectorIconSource -> {
            SubMenu(
                label = title,
                isEnabled = isEnabled,
                submenuContent = submenuContent,
                icon = iconSource.value,
            )
        }

        null -> {
            SubMenu(
                label = title,
                isEnabled = isEnabled,
                submenuContent = submenuContent,
            )
        }
    }
}
