package com.svdatcore.datload.android.ui.configurable

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.svdatcore.datload.android.ui.SheetHeader
import com.svdatcore.datload.android.ui.SheetTitle
import com.svdatcore.datload.android.ui.SheetUI
import com.svdatcore.datload.shared.ui.widget.Text
import com.svdatcore.datload.shared.util.OnFullyDismissed
import com.svdatcore.datload.shared.util.ResponsiveDialog
import com.svdatcore.datload.shared.util.rememberResponsiveDialogState
import com.svdatcore.core.util.compose.StringSource

@Composable
fun ConfigurableSheet(
    title: StringSource,
    isOpened: Boolean,
    onDismiss: () -> Unit,
    headerActions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val dialogState = rememberResponsiveDialogState(isOpened)
    LaunchedEffect(isOpened) {
        when (isOpened) {
            true -> dialogState.show()
            false -> dialogState.hide()
        }
    }
    dialogState.OnFullyDismissed {
        onDismiss()
    }
    ResponsiveDialog(
        state = dialogState,
        onDismiss = dialogState::hide,
    ) {
        SheetUI(
            header = {
                SheetHeader(
                    headerTitle = {
                        SheetTitle(
                            title.rememberString()
                        )
                    },
                    headerActions = headerActions,
                )
            }
        ) {
            content()
        }
    }
}
