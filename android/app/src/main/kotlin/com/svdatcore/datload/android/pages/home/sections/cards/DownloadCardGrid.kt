package com.svdatcore.datload.android.pages.home.sections.cards

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.svdatcore.core.downloader.monitor.IDownloadItemState
import com.svdatcore.datload.shared.util.FileIconProvider
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason

private val cardMinWidth = 300.dp
private val cardGap = 10.dp

/**
 * The downloads as cards: one column on a phone, as many as fit on wider screens.
 * A long press starts the selection, then a tap adds or removes a card and Back leaves the selection.
 */
@Composable
fun DownloadCardGrid(
    downloads: List<IDownloadItemState>,
    selectedIds: List<Long>,
    errorReasons: Map<Long, DownloadErrorReason>,
    isFiltered: Boolean,
    onClick: (IDownloadItemState) -> Unit,
    onSelectionChange: (id: Long, isSelected: Boolean) -> Unit,
    onClearSelection: () -> Unit,
    fileIconProvider: FileIconProvider,
    gridState: LazyGridState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val isSelecting = selectedIds.isNotEmpty()
    val selectedIdSet = remember(selectedIds) { selectedIds.toSet() }
    BackHandler(isSelecting, onClearSelection)
    Box(modifier) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(cardMinWidth),
            modifier = Modifier.fillMaxSize(),
            state = gridState,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(cardGap),
            horizontalArrangement = Arrangement.spacedBy(cardGap),
        ) {
            items(downloads, key = { it.id }) { item ->
                val isSelected = item.id in selectedIdSet
                val toggleSelection = { onSelectionChange(item.id, !isSelected) }
                DownloadCard(
                    item = item,
                    errorReason = errorReasons[item.id],
                    isSelected = isSelected.takeIf { isSelecting },
                    onClick = { if (isSelecting) toggleSelection() else onClick(item) },
                    onLongClick = toggleSelection,
                    fileIconProvider = fileIconProvider,
                    modifier = Modifier.animateItem(),
                )
            }
        }
        if (downloads.isEmpty()) {
            EmptyCards(isFiltered, contentPadding)
        }
    }
}
