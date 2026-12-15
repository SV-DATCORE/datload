package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs
import com.svdatcore.core.util.compose.combineStringSources
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.resources.Res

object YouTubeFormatLabels {
    /**
     * for a list that mixes videos and sounds
     */
    fun fileType(format: YouTubeFormat): StringSource {
        val kind = when (format) {
            is YouTubeFormat.Video -> Res.string.youtube_video
            is YouTubeFormat.Audio -> Res.string.youtube_audio
        }
        return listOf(kind.asStringSource(), shortFileType(format)).combineStringSources(" · ")
    }

    fun shortFileType(format: YouTubeFormat): StringSource = when (format) {
        is YouTubeFormat.Video -> format.container.label
        is YouTubeFormat.Audio -> format.codec.label
    }.asStringSource()

    /**
     * @param bestLabel what the best quality is for the current video, when it is known
     */
    fun resolution(resolution: Int?, bestLabel: String? = null): StringSource = when {
        resolution != null -> "${resolution}p".asStringSource()
        bestLabel != null -> Res.string.youtube_best_quality_with_detail.asStringSourceWithARgs(
            Res.string.youtube_best_quality_with_detail_createArgs(detail = bestLabel)
        )

        else -> Res.string.youtube_best_quality.asStringSource()
    }

    fun bitrate(kbps: Int?): StringSource {
        if (kbps == null) return Res.string.youtube_best_quality.asStringSource()
        return Res.string.youtube_bitrate_value.asStringSourceWithARgs(
            Res.string.youtube_bitrate_value_createArgs(bitrate = kbps.toString())
        )
    }
}
