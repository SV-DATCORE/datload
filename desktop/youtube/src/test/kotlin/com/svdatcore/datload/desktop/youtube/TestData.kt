package com.svdatcore.datload.desktop.youtube

import com.svdatcore.datload.desktop.youtube.metadata.MediaStream
import com.svdatcore.datload.desktop.youtube.metadata.YouTubeVideoInfo

fun videoInfo(
    title: String = "Titre",
    videoId: String = "aqz-KE-bpKQ",
    isLive: Boolean = false,
    streams: List<MediaStream> = listOf(picture(1080), picture(480), sound()),
) = YouTubeVideoInfo(videoId, title, author = "Auteur", durationSeconds = 60.0, isLive = isLive, streams = streams)

fun picture(resolution: Int, sizeBytes: Long = resolution * 1000L) = MediaStream(
    formatId = "v$resolution", extension = "mp4", videoCodec = "avc1.64", audioCodec = null, resolution = resolution,
    label = "${resolution}p", fps = 30.0, bitrateKbps = 1000.0, sizeBytes = sizeBytes,
)

fun sound(sizeBytes: Long = 5000) = MediaStream(
    formatId = "140", extension = "m4a", videoCodec = null, audioCodec = "mp4a.40.2", resolution = null,
    label = null, fps = null, bitrateKbps = 128.0, sizeBytes = sizeBytes,
)

fun bigBuckBunnyJson(): String {
    return requireNotNull(object {}.javaClass.getResource("/youtube/big-buck-bunny.json")).readText()
}
