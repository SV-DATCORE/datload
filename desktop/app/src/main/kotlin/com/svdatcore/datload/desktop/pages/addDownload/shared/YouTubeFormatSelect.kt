package com.svdatcore.datload.desktop.pages.addDownload.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.svdatcore.core.util.compose.IconSource
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.core.util.ifThen
import com.svdatcore.datload.desktop.youtube.format.FormatMemory
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormatOptions
import com.svdatcore.datload.desktop.youtube.ui.YouTubeFormatLabels
import com.svdatcore.datload.desktop.youtube.ui.YouTubeQualityChoices
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.widget.Text
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.ui.WithContentAlpha
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.theme.myShapes
import com.svdatcore.datload.shared.util.ui.theme.myTextSizes
import com.svdatcore.datload.shared.util.ui.widget.MyIcon

/**
 * Video or sound, then the kind of file, then its quality.
 *
 * @param options what the video offers, null while it is unknown or when several videos share the choice
 */
@Composable
fun YouTubeFormatSelect(
    format: YouTubeFormat,
    lastFormats: FormatMemory,
    options: YouTubeFormatOptions?,
    onFormatSelected: (YouTubeFormat) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        KindSwitch(format, lastFormats, onFormatSelected)
        Spacer(Modifier.width(8.dp))
        FormatDropDown(
            selected = format.fileType,
            choices = YouTubeFormat.fileTypes.filter { it::class == format::class },
            label = YouTubeFormatLabels::shortFileType,
            onSelected = { onFormatSelected(format.withFileType(it)) },
            modifier = Modifier.weight(1f),
        )
        val qualities = YouTubeQualityChoices.of(format, options)
        if (qualities.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            FormatDropDown(
                selected = YouTubeQualityChoices.selected(format, options) ?: qualities.first(),
                choices = qualities,
                label = { it.label },
                onSelected = { onFormatSelected(it.format) },
                modifier = Modifier.weight(format.qualityWeight()),
            )
        }
    }
}

/**
 * How wide the quality is, compared with the kind of file:
 * "Best (2160p60)" needs more room than "MP4", and "OGG (Vorbis)" as much as "Best quality".
 */
private fun YouTubeFormat.qualityWeight(): Float = when (this) {
    is YouTubeFormat.Video -> 1.45f
    is YouTubeFormat.Audio -> 1.1f
}

@Composable
private fun KindSwitch(
    format: YouTubeFormat,
    lastFormats: FormatMemory,
    onFormatSelected: (YouTubeFormat) -> Unit,
) {
    val shape = myShapes.defaultRounded
    Row(
        Modifier
            .clip(shape)
            .border(1.dp, myColors.onBackground / 0.1f, shape)
            .background(myColors.surface / 50)
            .selectableGroup()
    ) {
        Kind(
            selected = format is YouTubeFormat.Video,
            icon = MyIcons.videoFile,
            title = myStringResource(Res.string.youtube_video),
            onClick = { onFormatSelected(lastFormats.video) },
        )
        Kind(
            selected = format is YouTubeFormat.Audio,
            icon = MyIcons.musicFile,
            title = myStringResource(Res.string.youtube_audio),
            onClick = { onFormatSelected(lastFormats.audio) },
        )
    }
}

@Composable
private fun Kind(
    selected: Boolean,
    icon: IconSource,
    title: String,
    onClick: () -> Unit,
) {
    WithContentAlpha(if (selected) 1f else 0.6f) {
        Row(
            modifier = Modifier
                .ifThen(selected) { background(myColors.primary / 0.25f) }
                .selectable(selected = selected, role = Role.RadioButton) { if (!selected) onClick() }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MyIcon(icon, null, Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                title,
                maxLines = 1,
                fontSize = myTextSizes.base,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun <T> FormatDropDown(
    selected: T,
    choices: List<T>,
    label: (T) -> StringSource,
    onSelected: (T) -> Unit,
    modifier: Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    DialogDropDown(
        selectedItem = selected,
        possibleItems = choices,
        onItemSelected = onSelected,
        modifier = modifier,
        dropdownOpen = isOpen,
        onRequestOpenDropDown = { isOpen = true },
        onRequestCloseDropDown = { isOpen = false },
        dropDownSize = DpSize(180.dp, 250.dp),
        renderItem = {
            Text(label(it).rememberString(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        renderEmpty = {},
    )
}
