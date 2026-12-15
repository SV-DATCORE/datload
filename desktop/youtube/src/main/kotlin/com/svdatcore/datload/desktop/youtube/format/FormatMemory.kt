package com.svdatcore.datload.desktop.youtube.format

import kotlinx.serialization.Serializable

/**
 * The last choices of the user, proposed for the next link.
 *
 * @property alternative the last choice of the other kind: the sound when a video is selected, and the opposite
 */
@Serializable
data class FormatMemory(
    val selected: YouTubeFormat = YouTubeFormat.default,
    val alternative: YouTubeFormat = YouTubeFormat.Audio(AudioCodec.MP3),
) {
    val video: YouTubeFormat get() = if (selected is YouTubeFormat.Video) selected else alternative
    val audio: YouTubeFormat get() = if (selected is YouTubeFormat.Audio) selected else alternative

    fun remember(format: YouTubeFormat): FormatMemory {
        return if (format::class == selected::class) copy(selected = format) else FormatMemory(format, alternative = selected)
    }
}
