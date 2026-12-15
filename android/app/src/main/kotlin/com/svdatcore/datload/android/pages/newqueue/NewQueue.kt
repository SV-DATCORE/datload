package com.svdatcore.datload.android.pages.newqueue

import androidx.compose.runtime.Composable
import com.svdatcore.datload.android.ui.configurable.SheetInput
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.widget.MyTextField
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.resources.myStringResource

@Composable
fun NewQueueSheet(
    onQueueCreate: (String) -> Unit,
    isOpened: Boolean,
    onCloseRequest: () -> Unit,
) {
    SheetInput(
        title = Res.string.add_new_queue.asStringSource(),
        validate = { it.isNotEmpty() },
        isOpened = isOpened,
        initialValue = { "" },
        onDismiss = onCloseRequest,
        onConfirm = onQueueCreate,
        inputContent = {
            MyTextField(
                modifier = it.modifier,
                text = it.editingValue,
                onTextChange = it.setEditingValue,
                placeholder = myStringResource(Res.string.queue_name),
            )
        },
    )
}
