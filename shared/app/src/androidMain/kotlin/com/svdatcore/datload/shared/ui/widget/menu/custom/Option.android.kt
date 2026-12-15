package com.svdatcore.datload.shared.ui.widget.menu.custom

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Popup
import com.svdatcore.datload.shared.ui.widget.rememberMyComponentRectPositionProvider
import com.svdatcore.core.util.compose.action.MenuItem

/**
 * TODO (KMP) implement it based on design
 * it's our context menu!
 */
@Composable
actual fun ShowOptionsInPopup(
    menu: MenuItem.SubMenu,
    onDismissRequest: () -> Unit
) {
    Popup(
        popupPositionProvider = rememberMyComponentRectPositionProvider(
            alignment = Alignment.BottomEnd
        ),
        onDismissRequest = onDismissRequest
    ) {
        RenderOptions(menu, onDismissRequest)
    }
}
