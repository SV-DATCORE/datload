package com.svdatcore.datload.desktop.pages.addDownload.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.datload.desktop.youtube.ui.YouTubeComponents
import com.svdatcore.datload.desktop.youtube.ui.YouTubeComponentsMessage
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.widget.ActionButton
import com.svdatcore.datload.shared.ui.widget.Text
import com.svdatcore.datload.shared.util.LocalSizeUnit
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.theme.myShapes
import com.svdatcore.datload.shared.util.ui.theme.myTextSizes

/**
 * Asks before installing the programs YouTube needs, then shows the progress. Empty once everything is here.
 */
@Composable
fun YouTubeComponentsPanel(
    components: YouTubeComponents,
    modifier: Modifier = Modifier,
) {
    val state by components.state.collectAsState()
    val messages = YouTubeComponentsMessage.of(state, LocalSizeUnit.current)
    if (messages.isEmpty()) return
    val shape = myShapes.defaultRounded
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, myColors.info / 0.5f, shape)
            .background(myColors.info / 0.1f)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            messages.forEach {
                Text(
                    it.rememberString(),
                    fontSize = myTextSizes.sm,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (YouTubeComponentsMessage.canInstall(state)) {
            Spacer(Modifier.width(8.dp))
            ActionButton(
                text = myStringResource(Res.string.youtube_components_install),
                onClick = components::install,
            )
        }
    }
}
