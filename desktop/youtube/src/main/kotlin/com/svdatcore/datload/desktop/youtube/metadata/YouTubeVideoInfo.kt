package com.svdatcore.datload.desktop.youtube.metadata

/**
 * @property resolution short side of the picture in pixels
 * @property label the name YouTube gives to this quality, for example "1080p60"
 */
data class MediaStream(
    val formatId: String,
    val extension: String?,
    val videoCodec: String?,
    val audioCodec: String?,
    val resolution: Int?,
    val label: String?,
    val fps: Double?,
    val bitrateKbps: Double?,
    val sizeBytes: Long?,
) {
    val hasVideo: Boolean get() = videoCodec != null
    val hasAudio: Boolean get() = audioCodec != null
}

data class YouTubeVideoInfo(
    val videoId: String,
    val title: String,
    val author: String?,
    val durationSeconds: Double?,
    val isLive: Boolean,
    val streams: List<MediaStream>,
)
