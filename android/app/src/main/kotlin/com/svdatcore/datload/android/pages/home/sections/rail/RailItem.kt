package com.svdatcore.datload.android.pages.home.sections.rail

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.svdatcore.core.util.compose.IconSource
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.theme.myShapes
import com.svdatcore.datload.shared.util.ui.widget.MyIcon

private val railItemSize = 48.dp

/**
 * An icon of the rail. [label] is its only name, so screen readers get it.
 * [isSelected] is null for an action, which can never be the current entry.
 * [menu] may open a popup at the given offset from the top left corner of this item, so that it does not cover the icon.
 */
@Composable
internal fun RailItem(
    icon: IconSource,
    label: String,
    isSelected: Boolean?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    menu: @Composable (offset: Offset) -> Unit = {},
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val menuOffset = with(LocalDensity.current) { Offset(x = if (isRtl) 0f else railItemSize.toPx(), y = 0f) }
    Box {
        Box(
            modifier = Modifier
                .size(railItemSize)
                .clip(myShapes.defaultRounded)
                .background(if (isSelected == true) myColors.primary else Color.Transparent)
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = onLongClick?.let { myStringResource(Res.string.more_options) },
                    onLongClick = onLongClick,
                    onClick = onClick,
                )
                .semantics { isSelected?.let { selected = it } },
            contentAlignment = Alignment.Center,
        ) {
            MyIcon(
                icon = icon,
                contentDescription = label,
                modifier = Modifier.size(22.dp),
                tint = if (isSelected == true) myColors.onPrimary else myColors.onBackground / 0.65f,
            )
        }
        menu(menuOffset)
    }
}
