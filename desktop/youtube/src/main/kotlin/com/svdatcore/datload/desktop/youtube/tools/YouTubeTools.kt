package com.svdatcore.datload.desktop.youtube.tools

import java.io.File

/**
 * YouTube signs its addresses with JavaScript, so yt-dlp needs something to run it.
 */
data class JsRuntime(val kind: Kind, val executable: File) {
    enum class Kind(val ytDlpName: String) {
        DENO("deno"),
        NODE("node"),
    }
}

/**
 * everything needed to download from YouTube, ready to run
 */
data class YouTubeTools(
    val ytDlp: File,
    val ffmpeg: File,
    val jsRuntime: JsRuntime,
)
