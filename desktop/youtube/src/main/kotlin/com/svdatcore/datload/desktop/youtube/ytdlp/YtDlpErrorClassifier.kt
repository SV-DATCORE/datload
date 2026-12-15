package com.svdatcore.datload.desktop.youtube.ytdlp

import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure

object YtDlpErrorClassifier {
    private const val ERROR = "ERROR:"

    // the first match wins, so precise messages come before general ones
    private val rules: List<Pair<Regex, YouTubeFailure>> = listOf(
        "confirm your age|age.restricted|inappropriate for some users" to YouTubeFailure.AGE_RESTRICTED,
        "not a bot" to YouTubeFailure.BOT_CHECK,
        "private video|members.only|join this channel|requires payment|purchase" to YouTubeFailure.PRIVATE,
        "in your country|geo.?restrict" to YouTubeFailure.GEO_BLOCKED,
        "live event will begin|premieres in|live stream|is live" to YouTubeFailure.LIVE,
        "drm protected" to YouTubeFailure.PROTECTED,
        "requested format is not available|no video formats" to YouTubeFailure.FORMAT_UNAVAILABLE,
        "no space left|errno 28|not enough space" to YouTubeFailure.DISK_FULL,
        "unavailable|has been removed|no longer available|does not exist|terminated" to YouTubeFailure.UNAVAILABLE,
        "unable to connect|timed out|connection|resolve|http error (403|429|5\\d\\d)|unable to download|network"
                to YouTubeFailure.NETWORK,
        "postprocessing|conversion failed|ffmpeg|ffprobe" to YouTubeFailure.CONVERSION,
    ).map { (pattern, failure) -> Regex(pattern, RegexOption.IGNORE_CASE) to failure }

    private val extractorPrefix = Regex("""^\[[^]]+]\s*(?:[A-Za-z0-9_-]{1,16}:)?\s*""")
    private val advice = Regex("""\s*(?:;\s*please report this issue|Use --|See\s+https?://|\(caused by).*$""")

    fun classify(errorLines: List<String>, exitCode: Int): YouTubeException {
        val error = errorLines.lastOrNull { it.startsWith(ERROR) }?.removePrefix(ERROR)?.trim()
            ?: return YouTubeException(YouTubeFailure.UNKNOWN, "yt-dlp stopped with code $exitCode")
        val failure = rules.firstOrNull { (pattern) -> pattern.containsMatchIn(error) }?.second
            ?: YouTubeFailure.UNKNOWN
        return YouTubeException(failure, readable(error))
    }

    private fun readable(error: String): String {
        return error.replace(extractorPrefix, "").replace(advice, "").trim().ifEmpty { error }
    }
}
