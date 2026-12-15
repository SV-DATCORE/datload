package com.svdatcore.datload.android.pages.home.sections.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.svdatcore.core.downloader.monitor.IDownloadItemState
import com.svdatcore.core.downloader.monitor.ProcessingDownloadItemState
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.singledownloadpage.createStatusStringWithReason
import com.svdatcore.datload.shared.ui.widget.Text
import com.svdatcore.datload.shared.util.LocalSizeUnit
import com.svdatcore.datload.shared.util.LocalSpeedUnit
import com.svdatcore.datload.shared.util.LocalUseRelativeDateTime
import com.svdatcore.datload.shared.util.TimeNames
import com.svdatcore.datload.shared.util.convertPositiveSizeToHumanReadable
import com.svdatcore.datload.shared.util.convertPositiveSpeedToHumanReadable
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason
import com.svdatcore.datload.shared.util.prettifyRelativeTime
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.theme.myTextSizes
import com.svdatcore.datload.shared.util.ui.widget.MyIcon
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.format.char
import kotlinx.datetime.periodUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val META_SEPARATOR = " · "

/** Keep "2.1 GiB" in that order inside a right-to-left sentence. */
private const val FIRST_STRONG_ISOLATE = '\u2068'
private const val POP_DIRECTIONAL_ISOLATE = '\u2069'

private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3600

/** The day only: the time would not fit next to the state on a phone. */
private val dayFormat = LocalDateTime.Format {
    year()
    char('/')
    monthNumber()
    char('/')
    day()
}

/** Size, speed and time left of a running download; size, state and date of the others. */
@Composable
internal fun CardMetaLine(
    item: IDownloadItemState,
    errorReason: DownloadErrorReason?,
    modifier: Modifier = Modifier,
) {
    val meta = remember(item) { cardMetaOf(item) }
    val isRunning = CardMeta.Speed in meta
    val shownError = errorReason.takeUnless { isRunning }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (item is ProcessingDownloadItemState && item.supportResume == false) {
            NotResumableIcon()
            Spacer(Modifier.width(4.dp))
        }
        // On a narrow card the date would wrap to a second line, which is not drawn: the state matters more
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            maxLines = 1,
        ) {
            Text(
                text = meta
                    .map { "$FIRST_STRONG_ISOLATE${cardMetaText(it, item, shownError)}$POP_DIRECTIONAL_ISOLATE" }
                    .joinToString(META_SEPARATOR),
                color = if (shownError == null) myColors.cardSecondaryText else myColors.errorText,
                fontSize = myTextSizes.sm,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!isRunning && shownError == null) {
                AddedDate(item.dateAdded)
            }
        }
    }
}

@Composable
private fun cardMetaText(
    meta: CardMeta,
    item: IDownloadItemState,
    errorReason: DownloadErrorReason?,
): String = when (meta) {
    CardMeta.Size ->
        convertPositiveSizeToHumanReadable(cardSizeOf(item), LocalSizeUnit.current).rememberString()

    CardMeta.Speed ->
        convertPositiveSpeedToHumanReadable((item as? ProcessingDownloadItemState)?.speed ?: 0, LocalSpeedUnit.current)

    CardMeta.TimeLeft ->
        timeLeftText((item as? ProcessingDownloadItemState)?.remainingTime ?: 0)

    CardMeta.Status ->
        createStatusStringWithReason(item, errorReason).rememberString()
}

/** "2 hr 5 min left", "17 min left", "38 sec left": more detail would not fit on a phone. */
private fun timeLeftText(totalSeconds: Long): String {
    val hours = (totalSeconds / SECONDS_PER_HOUR).toInt()
    return prettifyRelativeTime(
        hours = hours,
        minutes = (totalSeconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE).toInt(),
        seconds = (totalSeconds % SECONDS_PER_MINUTE).toInt(),
        isLater = true,
        count = if (hours > 0) 2 else 1,
        names = TimeNames.ShortNames,
    )
}

@Composable
private fun NotResumableIcon() {
    val label = "${myStringResource(Res.string.resume_support)}: ${myStringResource(Res.string.no)}"
    MyIcon(
        icon = MyIcons.pause,
        contentDescription = label,
        modifier = Modifier.size(12.dp),
        tint = myColors.errorText,
    )
}

@Composable
private fun AddedDate(dateAdded: Long) {
    Text(
        text = rememberAddedDate(dateAdded),
        modifier = Modifier.padding(start = 8.dp),
        color = myColors.cardSecondaryText,
        fontSize = myTextSizes.sm,
        maxLines = 1,
    )
}

@Composable
private fun rememberAddedDate(dateAdded: Long): String {
    val isRelative = LocalUseRelativeDateTime.current
    val text by produceState(addedDateText(dateAdded, isRelative), dateAdded, isRelative) {
        value = addedDateText(dateAdded, isRelative)
        while (isRelative) {
            delay(1.seconds)
            value = addedDateText(dateAdded, isRelative = true)
        }
    }
    return text
}

private fun addedDateText(dateAdded: Long, isRelative: Boolean): String {
    val instant = Instant.fromEpochMilliseconds(dateAdded)
    return if (isRelative) {
        prettifyRelativeTime(Clock.System.now().periodUntil(instant, TimeZone.UTC))
    } else {
        instant.toLocalDateTime(TimeZone.currentSystemDefault()).format(dayFormat)
    }
}
