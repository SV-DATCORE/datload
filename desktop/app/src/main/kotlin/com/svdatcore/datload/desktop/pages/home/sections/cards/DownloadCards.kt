package com.svdatcore.datload.desktop.pages.home.sections.cards

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.monitor.IDownloadItemState
import com.svdatcore.core.downloader.monitor.ProcessingDownloadItemState
import com.svdatcore.core.util.compose.action.MenuItem
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.desktop.pages.home.sections.DownloadItemProperties
import com.svdatcore.datload.desktop.pages.home.sections.LocalDownloadItemProperties
import com.svdatcore.datload.desktop.pages.home.sections.ShowDownloadOptions
import com.svdatcore.datload.desktop.pages.home.sections.StatusCell
import com.svdatcore.datload.shared.pages.home.DownloadKind
import com.svdatcore.datload.shared.ui.widget.Text
import com.svdatcore.datload.shared.util.*
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.theme.myTextSizes
import com.svdatcore.datload.shared.util.ui.widget.MyIcon

private val CardMinWidth = 300.dp
private val CardShape = RoundedCornerShape(12.dp)
private val ThumbShape = RoundedCornerShape(8.dp)
private val ThumbWidth = 48.dp
private val ThumbHeight = 64.dp
private const val META_SEPARATOR = " · "

/**
 * Datload card view of the download list: one card per download with a coloured
 * tile for its kind, its name, size, speed and time left, and its progress.
 *
 * Click selects, Ctrl/Cmd+click toggles the selection, double-click opens the file,
 * right-click shows the download's options.
 */
@Composable
fun DownloadCardGrid(
    modifier: Modifier,
    downloadList: List<IDownloadItemState>,
    selectionList: List<Long>,
    downloadOptions: MenuItem.SubMenu?,
    failedDownloadReasons: Map<Long, DownloadErrorReason>,
    fileIconProvider: FileIconProvider,
    gridState: LazyGridState,
    onSelectOnly: (Long) -> Unit,
    onToggleSelection: (Long, Boolean) -> Unit,
    onRequestOpenDownload: (Long) -> Unit,
    onRequestOpenOption: (IDownloadItemState) -> Unit,
    onRequestCloseOption: () -> Unit,
) {
    if (downloadList.isEmpty()) {
        EmptyCardsState(modifier)
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(CardMinWidth),
        state = gridState,
        modifier = modifier,
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(downloadList, key = { it.id }) { item ->
            val isSelected = item.id in selectionList
            DownloadCard(
                item = item,
                isSelected = isSelected,
                errorReason = failedDownloadReasons[item.id],
                fileIconProvider = fileIconProvider,
                onClick = { onSelectOnly(item.id) },
                onCtrlClick = { onToggleSelection(item.id, !isSelected) },
                onDoubleClick = { onRequestOpenDownload(item.id) },
                onSecondaryClick = { onRequestOpenOption(item) },
            )
        }
    }
    ShowDownloadOptions(
        options = downloadOptions,
        onDismiss = onRequestCloseOption,
    )
}

/** Shown instead of the grid when the current filter has no download. */
@Composable
private fun EmptyCardsState(modifier: Modifier) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(CardShape)
                .background(myColors.primary / 0.18f),
            contentAlignment = Alignment.Center,
        ) {
            MyIcon(
                icon = MyIcons.download,
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                tint = myColors.secondary,
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = myStringResource(Res.string.home_cards_empty_title),
            fontSize = myTextSizes.lg,
            color = myColors.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = myStringResource(Res.string.home_cards_empty_hint),
            fontSize = myTextSizes.base,
            color = myColors.onSurface / 0.6f,
        )
    }
}

@Composable
private fun DownloadCard(
    item: IDownloadItemState,
    isSelected: Boolean,
    errorReason: DownloadErrorReason?,
    fileIconProvider: FileIconProvider,
    onClick: () -> Unit,
    onCtrlClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onSecondaryClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val borderColor = when {
        isSelected -> myColors.primary
        isHovered -> myColors.onSurface / 0.18f
        else -> Color.Transparent
    }
    CompositionLocalProvider(
        LocalDownloadItemProperties provides DownloadItemProperties(
            isSelected = isSelected,
            iDownloadItemState = item,
        )
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .background(myColors.surface)
                .border(1.5.dp, borderColor, CardShape)
                .hoverable(interactionSource)
                .onClick(
                    keyboardModifiers = { !isCtrlPressed && !isMetaPressed },
                    onDoubleClick = onDoubleClick,
                    onClick = onClick,
                )
                .onClick(
                    keyboardModifiers = { isCtrlPressed || isMetaPressed },
                    onClick = onCtrlClick,
                )
                .onClick(
                    matcher = PointerMatcher.mouse(PointerButton.Secondary),
                    onClick = onSecondaryClick,
                )
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KindThumbnail(item, fileIconProvider)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = myTextSizes.base,
                    color = myColors.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = rememberMetaLine(item),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = myTextSizes.sm,
                    color = myColors.onSurface / 0.6f,
                )
                Spacer(Modifier.height(8.dp))
                StatusCell(item, errorReason)
            }
        }
    }
}

@Composable
private fun KindThumbnail(
    item: IDownloadItemState,
    fileIconProvider: FileIconProvider,
) {
    Box(
        Modifier
            .size(width = ThumbWidth, height = ThumbHeight)
            .clip(ThumbShape)
            .background(DownloadKind.of(item).color),
        contentAlignment = Alignment.Center,
    ) {
        MyIcon(
            icon = fileIconProvider.rememberIcon(item.name),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = Color.White / 0.92f,
        )
    }
}

/** "2.1 GB · 6.4 MB/s · 3 min" while downloading, the size otherwise. */
@Composable
private fun rememberMetaLine(item: IDownloadItemState): String {
    val size = convertPositiveSizeToHumanReadable(item.contentLength, LocalSizeUnit.current).rememberString()
    val processing = item as? ProcessingDownloadItemState
    if (processing == null || processing.status != DownloadJobStatus.Downloading) {
        return size
    }
    val speed = convertPositiveSpeedToHumanReadable(processing.speed, LocalSpeedUnit.current)
    val remaining = processing.remainingTime
        ?.let { convertTimeRemainingToHumanReadable(it, TimeNames.ShortNames) }
    return listOfNotNull(size, speed, remaining).joinToString(META_SEPARATOR)
}
