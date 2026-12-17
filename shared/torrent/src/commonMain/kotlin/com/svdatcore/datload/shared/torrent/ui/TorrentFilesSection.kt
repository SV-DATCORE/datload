package com.svdatcore.datload.shared.torrent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.torrent.metadata.TorrentFile
import com.svdatcore.datload.shared.ui.widget.CheckBox
import com.svdatcore.datload.shared.ui.widget.Text
import com.svdatcore.datload.shared.util.LocalSizeUnit
import com.svdatcore.datload.shared.util.convertPositiveSizeToHumanReadable
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.ui.VerticalScrollableContent
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.theme.myShapes
import com.svdatcore.datload.shared.util.ui.theme.myTextSizes

/**
 * Lets the user choose the files of a torrent. Empty when there is only one.
 *
 * @param rowHeight a finger needs more space than a mouse
 */
@Composable
fun TorrentFilesSection(
    selection: TorrentFileSelection,
    modifier: Modifier = Modifier,
    rowHeight: Dp = ROW_HEIGHT,
) {
    val files by selection.files.collectAsState()
    val selected by selection.selected.collectAsState()
    if (files.isEmpty()) return
    val shape = myShapes.defaultRounded
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, myColors.onBackground / 0.1f, shape)
            .background(myColors.surface / 0.5f)
    ) {
        CheckableRow(
            text = myStringResource(Res.string.torrent_select_all_files),
            detail = myStringResource(
                Res.string.torrent_files_count,
                Res.string.torrent_files_count_createArgs(
                    selected = selected.size.toString(),
                    total = files.size.toString(),
                ),
            ),
            isChecked = selected.size == files.size,
            onCheckedChange = selection::selectAll,
            height = rowHeight,
        )
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(myColors.onBackground / 0.1f))
        val listState = rememberLazyListState()
        VerticalScrollableContent(listState, Modifier.heightIn(max = rowHeight * VISIBLE_ROWS)) {
            LazyColumn(state = listState) {
                items(files, key = TorrentFile::index) { file ->
                    CheckableRow(
                        text = file.path,
                        detail = convertPositiveSizeToHumanReadable(file.size, LocalSizeUnit.current).rememberString(),
                        isChecked = file.index in selected,
                        onCheckedChange = { selection.select(file, it) },
                        height = rowHeight,
                    )
                }
            }
        }
    }
}

/**
 * Finding what a magnet link contains can take minutes: says what is going on, and that nobody has to wait.
 */
@Composable
fun TorrentSearchText(inputs: TorrentNewDownloadInputs, modifier: Modifier = Modifier) {
    val isSearching by inputs.isSearching.collectAsState()
    if (!isSearching) return
    Text(
        myStringResource(Res.string.torrent_searching),
        modifier = modifier,
        fontSize = myTextSizes.sm,
        color = myColors.onBackground / 0.75f,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun CheckableRow(
    text: String,
    detail: String,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    height: Dp,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .toggleable(value = isChecked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // the whole row is the checkbox
        CheckBox(
            value = isChecked,
            onValueChange = onCheckedChange,
            modifier = Modifier.clearAndSetSemantics {},
            size = 16.dp,
        )
        Spacer(Modifier.width(8.dp))
        // the end of a path is what makes it different from the others
        Text(
            text,
            modifier = Modifier.weight(1f),
            fontSize = myTextSizes.sm,
            maxLines = 1,
            overflow = TextOverflow.StartEllipsis,
        )
        Spacer(Modifier.width(8.dp))
        Text(detail, fontSize = myTextSizes.sm, color = myColors.onBackground / 0.75f, maxLines = 1)
    }
}

private val ROW_HEIGHT = 28.dp
private const val VISIBLE_ROWS = 6

/**
 * What the section needs at most, for a window that can't change its size
 */
val TORRENT_FILES_HEIGHT = ROW_HEIGHT * (VISIBLE_ROWS + 1) + 1.dp
