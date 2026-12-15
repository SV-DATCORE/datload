package com.svdatcore.datload.desktop.youtube.format

import com.svdatcore.datload.desktop.youtube.metadata.MediaStream
import com.svdatcore.datload.desktop.youtube.metadata.YouTubeVideoInfo

data class ResolutionOption(val resolution: Int, val label: String)

/**
 * What can be asked for a given video, and how much there is to download.
 */
class YouTubeFormatOptions(info: YouTubeVideoInfo) {
    private val pictures = info.streams.filter { it.hasVideo && it.resolution != null && it.sizeBytes != null }
    private val sounds = info.streams.filter {
        it.hasAudio && !it.hasVideo && it.sizeBytes != null && !it.formatId.endsWith(REDUCED_DYNAMICS)
    }

    fun resolutionsFor(container: VideoContainer): List<ResolutionOption> {
        return picturesFor(container)
            .groupBy { it.resolution }
            .mapNotNull { (resolution, streams) ->
                resolution?.let { ResolutionOption(it, streams.maxBy { stream -> stream.fps ?: 0.0 }.label ?: "${it}p") }
            }
            .sortedByDescending { it.resolution }
    }

    /**
     * bytes to receive, before any conversion
     */
    fun estimateSize(format: YouTubeFormat): Long? {
        return when (format) {
            is YouTubeFormat.Audio -> bestSound(format.codec.sourceCodecPrefix)?.sizeBytes
            is YouTubeFormat.Video -> {
                val picture = bestPicture(format) ?: return null
                val sound = if (picture.hasAudio) 0 else bestSound(format.container.soundPrefix())?.sizeBytes ?: 0
                picture.sizeBytes?.plus(sound)
            }
        }
    }

    fun closestTo(format: YouTubeFormat): YouTubeFormat {
        if (format !is YouTubeFormat.Video || format.maxResolution == null) return format
        val available = resolutionsFor(format.container).map { it.resolution }
        val closest = available.firstOrNull { it <= format.maxResolution } ?: available.lastOrNull()
        return if (closest == null) format else format.copy(maxResolution = closest)
    }

    private fun picturesFor(container: VideoContainer): List<MediaStream> {
        return pictures.filter { stream ->
            container.videoCodecPrefix?.let { stream.videoCodec.orEmpty().startsWith(it) } ?: true
        }
    }

    private fun bestPicture(format: YouTubeFormat.Video): MediaStream? {
        val wanted = (closestTo(format) as YouTubeFormat.Video).maxResolution
            ?: resolutionsFor(format.container).firstOrNull()?.resolution
        return picturesFor(format.container)
            .filter { it.resolution == wanted }
            .sortedWith(
                compareBy<MediaStream> { if (it.extension == format.container.nativeExtension()) 0 else 1 }
                    .thenByDescending { it.fps ?: 0.0 }
                    .thenBy { if (it.videoCodec.orEmpty().startsWith(format.container.preferredCodec())) 0 else 1 }
            )
            .firstOrNull()
    }

    private fun bestSound(codecPrefix: String?): MediaStream? {
        val matching = sounds.filter { codecPrefix != null && it.audioCodec.orEmpty().startsWith(codecPrefix) }
        return matching.ifEmpty { sounds }.maxByOrNull { it.bitrateKbps ?: 0.0 }
    }

    private fun VideoContainer.nativeExtension() = if (this == VideoContainer.WEBM) "webm" else "mp4"
    private fun VideoContainer.preferredCodec() = when (this) {
        VideoContainer.WEBM -> "vp9"
        VideoContainer.MKV -> "av01"
        else -> "avc1"
    }

    private fun VideoContainer.soundPrefix() = when (this) {
        VideoContainer.WEBM, VideoContainer.MKV -> "opus"
        else -> "mp4a"
    }

    private companion object {
        // a quieter variant of the same sound, yt-dlp never picks it by itself
        const val REDUCED_DYNAMICS = "-drc"
    }
}
