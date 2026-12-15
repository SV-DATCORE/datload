package com.svdatcore.datload.android.pages.home.sections.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.svdatcore.core.downloader.monitor.CompletedDownloadItemState
import com.svdatcore.core.downloader.monitor.IDownloadItemState
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.pages.home.DownloadKind
import com.svdatcore.datload.shared.ui.widget.Text
import com.svdatcore.datload.shared.util.FileIconProvider
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.theme.myShapes
import com.svdatcore.datload.shared.util.ui.theme.myTextSizes
import com.svdatcore.datload.shared.util.ui.widget.MyIcon

private val thumbnailShape = RoundedCornerShape(8.dp)

/**
 * A download as a card: coloured thumbnail, name, details and progress bar.
 * [isSelected] is null while the user is not selecting downloads.
 */
@Composable
internal fun DownloadCard(
    item: IDownloadItemState,
    errorReason: DownloadErrorReason?,
    isSelected: Boolean?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    fileIconProvider: FileIconProvider,
    modifier: Modifier = Modifier,
) {
    val shape = myShapes.defaultRounded
    val selectionLabel = myStringResource(
        if (isSelected == true) Res.string.home_card_unselect else Res.string.home_card_select
    )
    Row(
        modifier = modifier
            .clip(shape)
            .background(myColors.surface)
            .border(1.5.dp, if (isSelected == true) myColors.primary else Color.Transparent, shape)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = if (isSelected == null) cardActionLabel(item) else selectionLabel,
                onLongClickLabel = selectionLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics { isSelected?.let { selected = it } }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CardThumbnail(item, isSelected == true, fileIconProvider)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.name,
                color = myColors.onSurface,
                fontSize = myTextSizes.base,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            Spacer(Modifier.height(2.dp))
            CardMetaLine(item, errorReason)
            Spacer(Modifier.height(10.dp))
            CardProgress(item)
        }
    }
}

@Composable
private fun CardThumbnail(
    item: IDownloadItemState,
    isSelected: Boolean,
    fileIconProvider: FileIconProvider,
) {
    Box(
        Modifier
            .size(width = 48.dp, height = 64.dp)
            .clip(thumbnailShape)
            .background(if (isSelected) myColors.primary else DownloadKind.of(item).color),
        contentAlignment = Alignment.Center,
    ) {
        MyIcon(
            icon = if (isSelected) MyIcons.check else fileIconProvider.rememberIcon(item.name),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = if (isSelected) myColors.onPrimary else cardThumbnailIcon,
        )
    }
}

@Composable
private fun CardProgress(item: IDownloadItemState) {
    val percent = cardPercentOf(item).takeUnless { item is CompletedDownloadItemState }
    Row(verticalAlignment = Alignment.CenterVertically) {
        CardProgressBar(item, Modifier.weight(1f))
        percent?.let {
            Text(
                text = "$it%",
                modifier = Modifier
                    .padding(start = 8.dp)
                    .widthIn(min = 28.dp),
                color = myColors.cardSecondaryText,
                fontSize = myTextSizes.sm,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun cardActionLabel(item: IDownloadItemState): String = myStringResource(
    when (cardActionOf(item)) {
        CardAction.Open -> Res.string.open_file
        CardAction.Pause -> Res.string.pause
        CardAction.Resume -> Res.string.resume
    }
)
