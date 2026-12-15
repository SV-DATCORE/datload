package com.svdatcore.datload.desktop.youtube.metadata

import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import com.svdatcore.datload.desktop.youtube.link.YouTubeLink
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.math.min
import kotlin.math.roundToInt

object YouTubeVideoInfoParser {
    private const val NO_CODEC = "none"
    private const val STORYBOARD = "mhtml"
    private val liveStates = setOf("is_live", "is_upcoming", "post_live")
    private val qualityName = Regex("""^\d{3,4}p\d*""")

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parse(text: String): YouTubeVideoInfo {
        val raw = try {
            json.decodeFromString<RawInfo>(text)
        } catch (e: SerializationException) {
            throw unreadable(e)
        } catch (e: IllegalArgumentException) {
            throw unreadable(e)
        }
        if (!YouTubeLink.isVideoId(raw.id)) throw unreadable(null)
        return YouTubeVideoInfo(
            videoId = raw.id,
            title = raw.title.orEmpty(),
            author = raw.channel ?: raw.uploader,
            durationSeconds = raw.duration,
            isLive = raw.isLive == true || raw.liveStatus in liveStates,
            streams = raw.formats.orEmpty().mapNotNull(::toStream),
        )
    }

    private fun unreadable(cause: Throwable?) = YouTubeException(
        failure = YouTubeFailure.UNKNOWN,
        message = "The answer about this video can't be read",
        cause = cause,
    )

    private fun toStream(format: RawFormat): MediaStream? {
        val videoCodec = format.videoCodec?.takeIf { it != NO_CODEC }
        val audioCodec = format.audioCodec?.takeIf { it != NO_CODEC }
        if (format.extension == STORYBOARD || (videoCodec == null && audioCodec == null)) return null
        val resolution = if (format.width != null && format.height != null) min(format.width, format.height) else null
        return MediaStream(
            formatId = format.formatId,
            extension = format.extension,
            videoCodec = videoCodec,
            audioCodec = audioCodec,
            resolution = resolution,
            label = resolution?.let { labelOf(format, it) },
            fps = format.fps,
            bitrateKbps = format.bitrate,
            sizeBytes = format.size ?: format.approximateSize,
        )
    }

    private fun labelOf(format: RawFormat, resolution: Int): String {
        qualityName.find(format.note.orEmpty())?.let { return it.value }
        val fps = format.fps?.roundToInt() ?: 0
        return if (fps > 30) "${resolution}p$fps" else "${resolution}p"
    }

    @Serializable
    private data class RawInfo(
        val id: String,
        val title: String? = null,
        val channel: String? = null,
        val uploader: String? = null,
        val duration: Double? = null,
        @SerialName("is_live") val isLive: Boolean? = null,
        @SerialName("live_status") val liveStatus: String? = null,
        val formats: List<RawFormat>? = null,
    )

    @Serializable
    private data class RawFormat(
        @SerialName("format_id") val formatId: String = "",
        @SerialName("ext") val extension: String? = null,
        @SerialName("vcodec") val videoCodec: String? = null,
        @SerialName("acodec") val audioCodec: String? = null,
        val width: Int? = null,
        val height: Int? = null,
        val fps: Double? = null,
        @SerialName("tbr") val bitrate: Double? = null,
        @SerialName("filesize") val size: Long? = null,
        @SerialName("filesize_approx") val approximateSize: Long? = null,
        @SerialName("format_note") val note: String? = null,
    )
}
