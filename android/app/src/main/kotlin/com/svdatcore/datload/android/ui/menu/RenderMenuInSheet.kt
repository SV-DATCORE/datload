package com.svdatcore.datload.android.ui.menu

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import com.svdatcore.datload.android.ui.SheetHeader
import com.svdatcore.datload.android.ui.SheetTitle
import com.svdatcore.datload.android.ui.SheetUI
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.widget.TransparentIconActionButton
import com.svdatcore.datload.shared.util.OnFullyDismissed
import com.svdatcore.datload.shared.util.ResponsiveDialog
import com.svdatcore.datload.shared.util.ResponsiveDialogScope
import com.svdatcore.datload.shared.util.rememberResponsiveDialogState
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.core.util.compose.action.MenuItem
import com.svdatcore.core.util.compose.asStringSource

@Composable
private fun ResponsiveDialogScope.RenderMenuInSheetUi(
    menuStack: StackMenuState,
    onDismissRequest: () -> Unit,
) {
    val currentMenu = menuStack.currentMenu
    SheetUI(
        header = {
            SheetHeader(
                headerTitle = {
                    SheetTitle(
                        title = currentMenu.title.collectAsState().value.rememberString(),
                        icon = currentMenu.icon.collectAsState().value,
                    )
                },
                headerActions = {
                    if (menuStack.canGoBack) {
                        TransparentIconActionButton(
                            icon = MyIcons.back,
                            contentDescription = Res.string.back.asStringSource(),
                        ) {
                            menuStack.pop()
                        }
                    }
                    TransparentIconActionButton(
                        MyIcons.close,
                        Res.string.close.asStringSource()
                    ) {
                        onDismissRequest()
                    }
                }
            )
        }
    ) {
        BaseStackedMenu(
            menuStack = menuStack,
            onDismissRequest = onDismissRequest,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun RenderMenuInSheet(
    menu: MenuItem.SubMenu?,
    onDismissRequest: () -> Unit,
) {
    val responsiveDialogState = rememberResponsiveDialogState(false)
    LaunchedEffect(menu) {
        if (menu != null) {
            responsiveDialogState.show()
        } else {
            responsiveDialogState.hide()
        }
    }
    responsiveDialogState.OnFullyDismissed {
        onDismissRequest()
    }
    val hideDialog = responsiveDialogState::hide
    menu?.let {
        ResponsiveDialog(
            responsiveDialogState,
            hideDialog,
        ) {
            val menuStackState = rememberMenuStack(it)
            RenderMenuInSheetUi(menuStackState, hideDialog)
        }
    }
}
