package com.svdatcore.datload.desktop.pages.home.sections.rail

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.unit.dp
import com.svdatcore.core.util.compose.IconSource
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.datload.desktop.actions.gotoSettingsAction
import com.svdatcore.datload.desktop.actions.openQueuesAction
import com.svdatcore.datload.desktop.pages.home.CategoryOption
import com.svdatcore.datload.desktop.pages.home.HomeComponent
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.resources.icons.AppIcon
import com.svdatcore.datload.resources.icons.DatloadIcons
import com.svdatcore.datload.shared.pages.home.category.DefinedStatusCategories
import com.svdatcore.datload.shared.ui.widget.Tooltip
import com.svdatcore.datload.shared.util.category.Category
import com.svdatcore.datload.shared.util.category.rememberIconPainter
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.widget.MyIcon

private val RailWidth = 60.dp
private val RailItemSize = 42.dp
private val RailItemShape = RoundedCornerShape(12.dp)
private val RailLogoSize = 30.dp

/**
 * Datload home navigation rail: logo, status filters, one entry per download
 * category, then queues and settings at the bottom. Right-click on a category
 * opens its options (edit, delete, add).
 */
@Composable
fun HomeRail(
    component: HomeComponent,
    modifier: Modifier = Modifier,
) {
    val categories by component.categoryManager.categoriesFlow.collectAsState()
    val statusFilter = component.filterState.statusFilter
    val typeFilter = component.filterState.typeCategoryFilter
    val categoryOptions by component.categoryActions.collectAsState()

    Column(
        modifier
            .width(RailWidth)
            .fillMaxHeight()
            .background(railBackground())
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            imageVector = DatloadIcons.AppIcon,
            contentDescription = null,
            modifier = Modifier.size(RailLogoSize),
        )
        Spacer(Modifier.height(16.dp))
        for (status in DefinedStatusCategories.values()) {
            RailItem(
                icon = status.icon,
                label = status.name,
                selected = statusFilter == status && typeFilter == null,
                onClick = { component.onCategoryFilterChange(status, null) },
            )
        }
        RailDivider()
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            for (category in categories) {
                CategoryRailItem(
                    category = category,
                    selected = typeFilter?.id == category.id,
                    onClick = {
                        component.onCategoryFilterChange(DefinedStatusCategories.All, category)
                    },
                    onRequestOptions = { component.showCategoryOptions(category) },
                )
            }
        }
        RailDivider()
        RailItem(
            icon = MyIcons.queue,
            label = Res.string.queues.asStringSource(),
            selected = false,
            onClick = { openQueuesAction.onClick() },
        )
        RailItem(
            icon = MyIcons.settings,
            label = Res.string.settings.asStringSource(),
            selected = false,
            onClick = { gotoSettingsAction.onClick() },
        )
    }
    categoryOptions?.let {
        CategoryOption(
            categoryOptionMenuState = it,
            onDismiss = { component.closeCategoryOptions() },
        )
    }
}

@Composable
private fun CategoryRailItem(
    category: Category,
    selected: Boolean,
    onClick: () -> Unit,
    onRequestOptions: () -> Unit,
) {
    RailItem(
        icon = category.rememberIconPainter() ?: MyIcons.folder,
        label = category.name.asStringSource(),
        selected = selected,
        onClick = onClick,
        onSecondaryClick = onRequestOptions,
    )
}

@Composable
private fun RailItem(
    icon: IconSource,
    label: StringSource,
    selected: Boolean,
    onClick: () -> Unit,
    onSecondaryClick: (() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val background = when {
        selected -> myColors.primary
        isHovered -> myColors.onBackground / 0.08f
        else -> Color.Transparent
    }
    val tint = when {
        selected -> myColors.onPrimary
        isHovered -> myColors.onBackground
        else -> myColors.onBackground / 0.6f
    }
    Tooltip(
        tooltip = label,
        anchor = Alignment.CenterEnd,
        alignment = Alignment.CenterEnd,
    ) {
        Box(
            Modifier
                .padding(vertical = 3.dp)
                .size(RailItemSize)
                .clip(RailItemShape)
                .background(background)
                .hoverable(interactionSource)
                .onClick(interactionSource = interactionSource, onClick = onClick)
                .let {
                    if (onSecondaryClick == null) it
                    else it.onClick(
                        matcher = PointerMatcher.mouse(PointerButton.Secondary),
                        onClick = onSecondaryClick,
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            MyIcon(
                icon = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = tint,
            )
        }
    }
}

@Composable
private fun RailDivider() {
    Spacer(
        Modifier
            .padding(vertical = 10.dp)
            .width(28.dp)
            .height(1.dp)
            .background(myColors.onBackground / 0.12f)
    )
}

/** Slightly darker than the page background on dark themes, slightly tinted on light ones. */
@Composable
private fun railBackground(): Color {
    val colors = myColors
    return if (colors.isLight) colors.surface / 0.6f else Color.Black / 0.22f
}
