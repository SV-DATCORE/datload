package com.svdatcore.datload.desktop.pages.addDownload.multiple

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.datload.desktop.pages.addDownload.shared.YouTubeComponentsPanel
import com.svdatcore.datload.desktop.pages.addDownload.shared.YouTubeFormatSelect
import com.svdatcore.datload.desktop.youtube.ui.YouTubeNewDownloadInputs
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.widget.Text

/**
 * One choice for all the videos of the list. Each one can still be changed in its own settings.
 */
@Composable
internal fun YouTubeFormatForAll(
    videos: List<YouTubeNewDownloadInputs>,
    modifier: Modifier = Modifier,
) {
    val first = videos.firstOrNull() ?: return
    val format by first.format.collectAsState()
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${myStringResource(Res.string.youtube_format_for_all)}:")
            Spacer(Modifier.width(8.dp))
            YouTubeFormatSelect(
                format = format,
                lastFormats = first.lastFormats,
                options = null,
                onFormatSelected = { selected -> videos.forEach { it.format.value = selected } },
                modifier = Modifier.widthIn(max = 480.dp),
            )
        }
        YouTubeComponentsPanel(first.components, Modifier.padding(top = 8.dp))
    }
}
