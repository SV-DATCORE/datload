package com.svdatcore.datload.desktop.pages.addDownload.single

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.svdatcore.datload.desktop.pages.addDownload.shared.YouTubeComponentsPanel
import com.svdatcore.datload.desktop.pages.addDownload.shared.YouTubeFormatSelect
import com.svdatcore.datload.desktop.youtube.ui.YouTubeNewDownloadInputs

/**
 * What a YouTube link needs on top of the usual fields
 */
@Composable
internal fun YouTubeFormatSection(
    inputs: YouTubeNewDownloadInputs,
    modifier: Modifier = Modifier,
) {
    val format by inputs.format.collectAsState()
    val options by inputs.formatOptions.collectAsState()
    Column(modifier) {
        YouTubeFormatSelect(
            format = format,
            lastFormats = inputs.lastFormats,
            options = options,
            onFormatSelected = { inputs.format.value = it },
            modifier = Modifier.fillMaxWidth(),
        )
        YouTubeComponentsPanel(inputs.components, Modifier.padding(top = 8.dp))
    }
}
