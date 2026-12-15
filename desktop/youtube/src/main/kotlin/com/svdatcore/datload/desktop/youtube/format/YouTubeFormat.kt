package com.svdatcore.datload.desktop.youtube.format

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * @property videoCodecPrefix the only video codec this container can hold, or null when it accepts them all
 * @property needsConversion the picture must be encoded again instead of being copied
 */
enum class VideoContainer(
    val extension: String,
    val label: String,
    val videoCodecPrefix: String? = null,
    val needsConversion: Boolean = false,
) {
    MP4("mp4", "MP4"),
    MKV("mkv", "MKV"),
    WEBM("webm", "WebM"),
    MOV("mov", "MOV", videoCodecPrefix = H264),
    AVI("avi", "AVI", videoCodecPrefix = H264, needsConversion = true),
    FLV("flv", "FLV", videoCodecPrefix = H264),
}

private const val H264 = "avc1"

/**
 * @property sourceCodecPrefix the codec YouTube can already provide for this format, so the sound is copied as is
 * @property canHoldCover the file format can carry the cover picture
 * @property bitratesKbps the choices that make sense when the sound has to be encoded
 */
enum class AudioCodec(
    val extension: String,
    val label: String,
    val ytDlpName: String,
    val sourceCodecPrefix: String? = null,
    val canHoldCover: Boolean = true,
    val bitratesKbps: List<Int> = emptyList(),
) {
    MP3("mp3", "MP3", "mp3", bitratesKbps = listOf(320, 256, 192, 128)),
    M4A("m4a", "M4A (AAC)", "m4a", sourceCodecPrefix = "mp4a"),
    OPUS("opus", "Opus", "opus", sourceCodecPrefix = "opus"),
    FLAC("flac", "FLAC", "flac"),
    WAV("wav", "WAV", "wav", canHoldCover = false),
    VORBIS("ogg", "OGG (Vorbis)", "vorbis", bitratesKbps = listOf(320, 256, 192, 128)),
    AAC("aac", "AAC", "aac", sourceCodecPrefix = "mp4a", canHoldCover = false),
    ALAC("m4a", "ALAC", "alac"),
}

@Serializable
sealed interface YouTubeFormat {
    val fileExtension: String

    /**
     * the kind of file alone, at its best quality
     */
    val fileType: YouTubeFormat

    /**
     * @property maxResolution short side of the picture in pixels, null for the best one
     */
    @Serializable
    @SerialName("video")
    data class Video(
        val container: VideoContainer,
        val maxResolution: Int? = null,
    ) : YouTubeFormat {
        override val fileExtension: String get() = container.extension
        override val fileType: YouTubeFormat get() = Video(container)
    }

    /**
     * @property bitrateKbps null for the best quality
     */
    @Serializable
    @SerialName("audio")
    data class Audio(
        val codec: AudioCodec,
        val bitrateKbps: Int? = null,
    ) : YouTubeFormat {
        override val fileExtension: String get() = codec.extension
        override val fileType: YouTubeFormat get() = Audio(codec)
    }

    /**
     * the quality is kept when it still means something
     */
    fun withFileType(type: YouTubeFormat): YouTubeFormat = when (type) {
        is Video -> Video(type.container, (this as? Video)?.maxResolution)
        is Audio -> Audio(type.codec, (this as? Audio)?.bitrateKbps?.takeIf { it in type.codec.bitratesKbps })
    }

    companion object {
        val default: YouTubeFormat = Video(VideoContainer.MP4)
        val fileTypes: List<YouTubeFormat> =
            VideoContainer.entries.map { Video(it) } + AudioCodec.entries.map { Audio(it) }
    }
}
