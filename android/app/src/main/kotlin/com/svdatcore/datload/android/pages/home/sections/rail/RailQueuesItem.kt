package com.svdatcore.datload.android.pages.home.sections.rail

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.svdatcore.core.downloader.db.QueueModel
import com.svdatcore.core.util.compose.action.MenuItem
import com.svdatcore.core.util.compose.action.buildMenu
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.datload.android.ui.menu.RenderMenuInSinglePage
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.widget.rememberMyPopupPositionProviderAtPosition
import com.svdatcore.datload.shared.util.ui.icon.MyIcons

/** Opens the only queue at once, or asks which one when there are several. */
@Composable
internal fun RailQueuesItem(
    queues: List<QueueModel>,
    isSelected: Boolean,
    onQueueClick: (QueueModel) -> Unit,
) {
    var isChoosing by remember { mutableStateOf(false) }
    RailItem(
        icon = MyIcons.queue,
        label = myStringResource(Res.string.queues),
        isSelected = isSelected,
        onClick = {
            val onlyQueue = queues.singleOrNull()
            if (onlyQueue == null) isChoosing = true else onQueueClick(onlyQueue)
        },
        menu = { offset ->
            if (isChoosing) {
                QueueChoice(queues, offset, onQueueClick, onDismiss = { isChoosing = false })
            }
        },
    )
}

@Composable
private fun QueueChoice(
    queues: List<QueueModel>,
    offset: Offset,
    onQueueClick: (QueueModel) -> Unit,
    onDismiss: () -> Unit,
) {
    val menu = remember(queues, onQueueClick) {
        MenuItem.SubMenu(
            icon = MyIcons.queue,
            title = Res.string.queues.asStringSource(),
            items = buildMenu {
                queues.forEach { queue ->
                    item(title = queue.name.asStringSource()) { onQueueClick(queue) }
                }
            },
        )
    }
    Popup(
        popupPositionProvider = rememberMyPopupPositionProviderAtPosition(offset),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        RenderMenuInSinglePage(menu, onDismiss, Modifier.width(IntrinsicSize.Max))
    }
}
