package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.flow.mapStateFlow
import com.svdatcore.core.util.flow.mapTwoWayStateFlow
import com.svdatcore.datload.desktop.youtube.format.AudioCodec
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.configurable.Configurable
import com.svdatcore.datload.shared.ui.configurable.item.EnumConfigurable
import com.svdatcore.datload.shared.ui.configurable.item.StringConfigurable
import com.svdatcore.datload.shared.ui.configurable.item.ToggleableSpeedLimitConfigurable
import com.svdatcore.datload.shared.util.EmptyStringSource
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import com.svdatcore.datload.shared.util.convertPositiveSpeedToHumanReadable
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The settings of one download, used when it is added and when it is edited.
 */
internal object YouTubeConfigurables {
    fun format(
        format: MutableStateFlow<YouTubeFormat>,
        enabled: Boolean = true,
    ): List<Configurable<*>> = listOf(
        EnumConfigurable(
            title = Res.string.youtube_format.asStringSource(),
            description = Res.string.youtube_format_description.asStringSource(),
            backedBy = format.mapTwoWayStateFlow(map = { it.fileType }, unMap = { withFileType(it) }),
            itemTitle = YouTubeFormatLabels::fileType,
            possibleValues = YouTubeFormat.fileTypes,
            enabled = MutableStateFlow(enabled),
        ),
        resolution(format, enabled),
        bitrate(format, enabled),
    )

    private fun resolution(format: MutableStateFlow<YouTubeFormat>, enabled: Boolean): Configurable<Int?> {
        val current = format.value.maxResolution()
        return EnumConfigurable(
            title = Res.string.youtube_quality.asStringSource(),
            description = Res.string.youtube_quality_description.asStringSource(),
            backedBy = format.mapTwoWayStateFlow(
                map = { it.maxResolution() },
                unMap = { if (this is YouTubeFormat.Video) copy(maxResolution = it) else this },
            ),
            itemTitle = { YouTubeFormatLabels.resolution(it) },
            possibleValues = listOf(null) + (YouTubeQualityChoices.usualResolutions + listOfNotNull(current))
                .distinct().sortedDescending(),
            enabled = MutableStateFlow(enabled),
            visible = format.mapStateFlow { it is YouTubeFormat.Video },
        )
    }

    private fun bitrate(format: MutableStateFlow<YouTubeFormat>, enabled: Boolean): Configurable<Int?> {
        return EnumConfigurable(
            title = Res.string.youtube_bitrate.asStringSource(),
            description = Res.string.youtube_bitrate_description.asStringSource(),
            backedBy = format.mapTwoWayStateFlow(
                map = { (it as? YouTubeFormat.Audio)?.bitrateKbps },
                unMap = { if (this is YouTubeFormat.Audio) copy(bitrateKbps = it) else this },
            ),
            itemTitle = YouTubeFormatLabels::bitrate,
            possibleValues = listOf(null) + AudioCodec.entries.flatMap { it.bitratesKbps }.distinct().sortedDescending(),
            enabled = MutableStateFlow(enabled),
            visible = format.mapStateFlow { it is YouTubeFormat.Audio && it.codec.bitratesKbps.isNotEmpty() },
        )
    }

    private fun YouTubeFormat.maxResolution(): Int? = (this as? YouTubeFormat.Video)?.maxResolution

    fun speedLimit(limit: MutableStateFlow<Long>, units: SizeAndSpeedUnitProvider): Configurable<*> {
        return ToggleableSpeedLimitConfigurable(
            Res.string.download_item_settings_speed_limit.asStringSource(),
            Res.string.download_item_settings_speed_limit_description.asStringSource(),
            backedBy = limit,
            describe = {
                if (it == 0L) Res.string.unlimited.asStringSource()
                else convertPositiveSpeedToHumanReadable(it, units.speedUnit.value).asStringSource()
            },
        )
    }

    fun downloadPage(page: MutableStateFlow<String>): Configurable<*> {
        return StringConfigurable(
            Res.string.download_item_settings_download_page.asStringSource(),
            Res.string.download_item_settings_download_page_description.asStringSource(),
            backedBy = page,
            describe = { EmptyStringSource },
        )
    }
}
