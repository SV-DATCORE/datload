package com.svdatcore.datload.android.pages.home

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.svdatcore.datload.android.pages.home.sections.HomeLinkBar
import com.svdatcore.datload.android.pages.home.sections.cards.DownloadCardGrid
import com.svdatcore.datload.android.pages.home.sections.rail.HomeRail
import com.svdatcore.datload.android.pages.home.sections.rail.HomeRailActions
import com.svdatcore.datload.android.pages.home.sections.rail.HomeRailState
import com.svdatcore.datload.android.pages.home.sections.rail.railEntryOf
import com.svdatcore.datload.android.pages.home.sections.rail.showsEveryDownload
import com.svdatcore.datload.shared.pages.home.category.DefinedStatusCategories

/** Connects the parts of the home screen to [component]. The dialogs are left to [HomePage]. */
@Composable
internal fun HomeContent(component: HomeComponent, gridState: LazyGridState) {
    val isOverlayVisible by component.isOverlayVisible.collectAsState()
    val slots = remember(component, gridState) {
        HomeSlots(
            rail = { contentPadding -> Rail(component, contentPadding) },
            linkBar = { HomeLinkBar(component::onLinkSubmitted) },
            downloads = { contentPadding -> Downloads(component, gridState, contentPadding) },
            bottomBar = { Footer(Modifier, component) },
            menus = { modifier -> RenderAboveBottonNavigation(component, modifier) },
        )
    }
    HomeLayout(
        slots = slots,
        gridState = gridState,
        isDimmed = isOverlayVisible,
        onDimClick = component::onOverlayClicked,
    )
}

@Composable
private fun Rail(component: HomeComponent, contentPadding: PaddingValues) {
    val filterMode by component.filterMode
    val categories by component.categoryManager.categoriesFlow.collectAsState()
    val queues by component.queueManager.queues.collectAsState()
    val openedCategoryMenu by component.categoryActions.collectAsState()
    HomeRail(
        state = HomeRailState(
            selected = railEntryOf(filterMode),
            categories = categories,
            queues = queues.map { queue ->
                key(queue.id) { queue.queueModel.collectAsState().value }
            },
            openedCategoryMenu = openedCategoryMenu,
        ),
        actions = remember(component) { railActionsOf(component) },
        contentPadding = contentPadding,
    )
}

private fun railActionsOf(component: HomeComponent) = HomeRailActions(
    onStatusClick = { status -> component.onCategoryFilterChange(status, null) },
    onCategoryClick = { category -> component.onCategoryFilterChange(DefinedStatusCategories.All, category) },
    onOpenCategoryMenu = { category -> component.showCategoryOptions(category) },
    onCloseCategoryMenu = component::closeCategoryOptions,
    onQueueClick = component::onQueueFilterChange,
    onSettingsClick = component::openSettings,
)

@Composable
private fun Downloads(component: HomeComponent, gridState: LazyGridState, contentPadding: PaddingValues) {
    val downloads by component.sortedDownloadList.collectAsState()
    val selectedIds by component.selectionList.collectAsState()
    val errorReasons by component.failedDownloads.collectAsState()
    val filterMode by component.filterMode
    DownloadCardGrid(
        downloads = downloads,
        selectedIds = selectedIds,
        errorReasons = errorReasons,
        isFiltered = !filterMode.showsEveryDownload(component.filterState.textToSearch),
        onClick = component::onItemClicked,
        onSelectionChange = component::onItemSelectionChange,
        onClearSelection = component::clearSelection,
        fileIconProvider = component.fileIconProvider,
        gridState = gridState,
        contentPadding = contentPadding,
    )
}
