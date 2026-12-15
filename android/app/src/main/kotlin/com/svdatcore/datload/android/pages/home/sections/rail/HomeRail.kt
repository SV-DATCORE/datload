package com.svdatcore.datload.android.pages.home.sections.rail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.svdatcore.core.downloader.db.QueueModel
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.datload.android.pages.home.sections.CategoryOption
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.pages.home.CategoryActions
import com.svdatcore.datload.shared.pages.home.category.DefinedStatusCategories
import com.svdatcore.datload.shared.pages.home.category.DownloadStatusCategoryFilter
import com.svdatcore.datload.shared.util.category.Category
import com.svdatcore.datload.shared.util.category.rememberIconPainter
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.widget.MyIcon

/** Width of the rail, without the system bar or the camera cutout it may have on its side. */
val homeRailWidth = 56.dp

/** What the rail shows. */
@Immutable
data class HomeRailState(
    val selected: RailEntry,
    val categories: List<Category>,
    val queues: List<QueueModel>,
    /** The menu of the category that was long pressed, here or in the filter menu. */
    val openedCategoryMenu: CategoryActions?,
)

/** What the rail can ask for. */
@Immutable
data class HomeRailActions(
    val onStatusClick: (DownloadStatusCategoryFilter) -> Unit,
    val onCategoryClick: (Category) -> Unit,
    val onOpenCategoryMenu: (Category) -> Unit,
    val onCloseCategoryMenu: () -> Unit,
    val onQueueClick: (QueueModel) -> Unit,
    val onSettingsClick: () -> Unit,
)

/**
 * The icon rail on the side of the home screen: logo, filters, categories, queues and settings.
 * Everything between the logo and the settings scrolls when the screen is too short.
 */
@Composable
fun HomeRail(
    state: HomeRailState,
    actions: HomeRailActions,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(railBackground())
            .padding(contentPadding)
            .width(homeRailWidth),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RailLogo()
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StatusItems(state.selected, actions.onStatusClick)
            if (state.categories.isNotEmpty()) {
                RailDivider()
                CategoryItems(state, actions)
            }
            if (state.queues.isNotEmpty()) {
                RailDivider()
                RailQueuesItem(
                    queues = state.queues,
                    isSelected = state.selected == RailEntry.Queues,
                    onQueueClick = actions.onQueueClick,
                )
            }
        }
        RailItem(
            icon = MyIcons.settings,
            label = myStringResource(Res.string.settings),
            isSelected = null,
            onClick = actions.onSettingsClick,
        )
    }
}

@Composable
private fun RailLogo() {
    Box(Modifier.size(homeRailWidth), contentAlignment = Alignment.Center) {
        MyIcon(
            icon = MyIcons.appIcon,
            contentDescription = myStringResource(Res.string.app_title),
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun StatusItems(selected: RailEntry, onClick: (DownloadStatusCategoryFilter) -> Unit) {
    for (status in DefinedStatusCategories.values()) {
        RailItem(
            icon = status.icon,
            label = status.name.rememberString(),
            isSelected = selected == RailEntry.Status(status),
            onClick = { onClick(status) },
        )
    }
}

@Composable
private fun CategoryItems(state: HomeRailState, actions: HomeRailActions) {
    // the same menu can be opened from the filter menu, so only show the one that was asked for here
    var pressedCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(state.openedCategoryMenu) {
        if (state.openedCategoryMenu == null) pressedCategoryId = null
    }
    for (category in state.categories) {
        key(category.id) {
            RailItem(
                icon = category.rememberIconPainter() ?: MyIcons.folder,
                label = category.name,
                isSelected = state.selected == RailEntry.FileCategory(category.id),
                onClick = { actions.onCategoryClick(category) },
                onLongClick = {
                    pressedCategoryId = category.id
                    actions.onOpenCategoryMenu(category)
                },
                menu = { offset ->
                    state.openedCategoryMenu
                        ?.takeIf { pressedCategoryId == category.id }
                        ?.let { menu ->
                            CategoryOption(
                                categoryOptionMenuState = menu,
                                onDismiss = actions.onCloseCategoryMenu,
                                offset = offset,
                            )
                        }
                },
            )
        }
    }
}

@Composable
private fun RailDivider() {
    Spacer(Modifier.height(6.dp))
    Box(
        Modifier
            .size(width = 28.dp, height = 1.dp)
            .background(myColors.onBackground / 0.12f)
    )
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun railBackground(): Color =
    if (myColors.isLight) myColors.surface / 0.6f else Color.Black / 0.22f
