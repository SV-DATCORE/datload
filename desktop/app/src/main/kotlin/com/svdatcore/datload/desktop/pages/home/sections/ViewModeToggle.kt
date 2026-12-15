package com.svdatcore.datload.desktop.pages.home.sections

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.widget.Tooltip
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.ui.myColors

private val ToggleShape = RoundedCornerShape(10.dp)
private val ItemShape = RoundedCornerShape(8.dp)
private const val ICON_VIEWPORT = 16f

/** Switches the home download list between the card view and the table view. */
@Composable
fun ViewModeToggle(
    useCardView: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(ToggleShape)
            .background(myColors.surface)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ToggleItem(
            icon = GridIcon,
            label = Res.string.home_view_cards.asStringSource(),
            selected = useCardView,
            onClick = { onChange(true) },
        )
        ToggleItem(
            icon = ListIcon,
            label = Res.string.home_view_table.asStringSource(),
            selected = !useCardView,
            onClick = { onChange(false) },
        )
    }
}

@Composable
private fun ToggleItem(
    icon: ImageVector,
    label: StringSource,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Tooltip(tooltip = label) {
        Box(
            Modifier
                .size(30.dp)
                .clip(ItemShape)
                .background(if (selected) myColors.primary else Color.Transparent)
                .onClick(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(
                    if (selected) myColors.onPrimary else myColors.onSurface / 0.7f
                ),
            )
        }
    }
}

private fun PathBuilder.box(x: Float, y: Float, width: Float, height: Float) {
    moveTo(x, y)
    horizontalLineTo(x + width)
    verticalLineTo(y + height)
    horizontalLineTo(x)
    close()
}

private fun viewIcon(name: String, shapes: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 16.dp,
        defaultHeight = 16.dp,
        viewportWidth = ICON_VIEWPORT,
        viewportHeight = ICON_VIEWPORT,
    ).apply {
        path(fill = SolidColor(Color.Black), pathBuilder = shapes)
    }.build()

/** Four tiles. */
private val GridIcon: ImageVector by lazy {
    viewIcon("ViewCards") {
        box(1f, 1f, 6f, 6f)
        box(9f, 1f, 6f, 6f)
        box(1f, 9f, 6f, 6f)
        box(9f, 9f, 6f, 6f)
    }
}

/** Three rows. */
private val ListIcon: ImageVector by lazy {
    viewIcon("ViewTable") {
        box(1f, 2f, 14f, 2.5f)
        box(1f, 6.75f, 14f, 2.5f)
        box(1f, 11.5f, 14f, 2.5f)
    }
}
