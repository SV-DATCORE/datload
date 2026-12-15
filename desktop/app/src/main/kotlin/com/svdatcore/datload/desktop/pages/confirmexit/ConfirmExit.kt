package com.svdatcore.datload.desktop.pages.confirmexit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.svdatcore.datload.desktop.AppComponent
import com.svdatcore.datload.desktop.ui.widget.ConfirmDialog
import com.svdatcore.datload.desktop.ui.widget.ConfirmDialogType
import com.svdatcore.datload.resources.Res
import com.svdatcore.core.util.compose.asStringSource

@Composable
fun ConfirmExit(appComponent: AppComponent) {
    val showExitDialog by appComponent.showConfirmExitDialog.collectAsState()
    if (showExitDialog) {
        ConfirmDialog(
            Res.string.confirm_exit.asStringSource(),
            Res.string.confirm_exit_description.asStringSource(),
            onCancel = appComponent::closeConfirmExit,
            onConfirm = appComponent::exitAppAsync,
            type = ConfirmDialogType.Warning,
        )
    }
}