package com.svdatcore.datload.desktop.pages.siteexplorer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.svdatcore.datload.shared.ui.widget.CheckBox
import com.svdatcore.datload.shared.ui.widget.Text
import com.svdatcore.datload.shared.util.LocalSizeUnit
import com.svdatcore.datload.shared.util.convertPositiveSizeToHumanReadable
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.siteexplorer.SiteFile
import com.svdatcore.datload.shared.util.ui.MultiplatformVerticalScrollbar
import com.svdatcore.datload.shared.util.ui.WithContentAlpha
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.theme.myShapes
import com.svdatcore.datload.shared.util.ui.theme.myTextSizes

@Composable
internal fun SiteFileList(
    files: List<SiteFile>,
    chosen: Set<String>,
    onChoose: (SiteFile, Boolean) -> Unit,
    modifier: Modifier,
) {
    val state = rememberLazyListState()
    Row(modifier.clip(myShapes.defaultRounded).background(myColors.surface / 0.5f)) {
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), state) {
            items(files, key = { it.link }) { file ->
                SiteFileRow(file, isChosen = file.link in chosen, onChoose = { onChoose(file, it) })
            }
        }
        MultiplatformVerticalScrollbar(rememberScrollbarAdapter(state), Modifier.fillMaxHeight())
    }
}

@Composable
private fun SiteFileRow(file: SiteFile, isChosen: Boolean, onChoose: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onChoose(!isChosen) }.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckBox(value = isChosen, onValueChange = onChoose)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            WithContentAlpha(0.6f) {
                Text(file.link, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = myTextSizes.sm)
            }
        }
        file.size?.let {
            Spacer(Modifier.width(8.dp))
            Text(convertPositiveSizeToHumanReadable(it, LocalSizeUnit.current).rememberString(), maxLines = 1)
        }
    }
}
