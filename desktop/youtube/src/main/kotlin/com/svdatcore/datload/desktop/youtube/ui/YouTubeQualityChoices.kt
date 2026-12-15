package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormatOptions

data class YouTubeQualityChoice(val format: YouTubeFormat, val label: StringSource)

/**
 * The qualities that can be chosen for a kind of file, the best one first.
 */
object YouTubeQualityChoices {
    internal val usualResolutions: List<Int> = listOf(4320, 2160, 1440, 1080, 720, 480, 360, 240, 144)

    /**
     * @param options what the video offers, null while it is unknown or when several videos share the choice
     */
    fun of(format: YouTubeFormat, options: YouTubeFormatOptions?): List<YouTubeQualityChoice> = when (format) {
        is YouTubeFormat.Video -> resolutions(format, options)
        is YouTubeFormat.Audio -> bitrates(format)
    }

    fun selected(format: YouTubeFormat, options: YouTubeFormatOptions?): YouTubeQualityChoice? {
        val available = options?.closestTo(format) ?: format
        return of(format, options).firstOrNull { it.format == available }
    }

    private fun resolutions(format: YouTubeFormat.Video, options: YouTubeFormatOptions?): List<YouTubeQualityChoice> {
        val available = options?.resolutionsFor(format.container).orEmpty()
        val best = YouTubeQualityChoice(
            format.copy(maxResolution = null),
            YouTubeFormatLabels.resolution(null, bestLabel = available.firstOrNull()?.label),
        )
        val others = if (available.isEmpty()) {
            (usualResolutions + listOfNotNull(format.maxResolution)).distinct().sortedDescending().map {
                YouTubeQualityChoice(format.copy(maxResolution = it), YouTubeFormatLabels.resolution(it))
            }
        } else {
            available.map { YouTubeQualityChoice(format.copy(maxResolution = it.resolution), it.label.asStringSource()) }
        }
        return listOf(best) + others
    }

    private fun bitrates(format: YouTubeFormat.Audio): List<YouTubeQualityChoice> {
        if (format.codec.bitratesKbps.isEmpty()) return emptyList()
        return (listOf(null) + format.codec.bitratesKbps).map {
            YouTubeQualityChoice(format.copy(bitrateKbps = it), YouTubeFormatLabels.bitrate(it))
        }
    }
}
