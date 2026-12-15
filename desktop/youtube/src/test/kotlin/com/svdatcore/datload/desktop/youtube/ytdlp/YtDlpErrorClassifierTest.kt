package com.svdatcore.datload.desktop.youtube.ytdlp

import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain

class YtDlpErrorClassifierTest : FunSpec({
    mapOf(
        "ERROR: [youtube] aaaaaaaaaaa: This video is unavailable" to YouTubeFailure.UNAVAILABLE,
        "ERROR: [youtube] x: Video unavailable. This video has been removed by the uploader" to YouTubeFailure.UNAVAILABLE,
        "ERROR: [youtube] x: Private video. Sign in if you've been granted access to this video" to YouTubeFailure.PRIVATE,
        "ERROR: [youtube] x: Join this channel to get access to members-only content like this video" to YouTubeFailure.PRIVATE,
        "ERROR: [youtube] x: Sign in to confirm your age. Use --cookies-from-browser" to YouTubeFailure.AGE_RESTRICTED,
        "ERROR: [youtube] x: Sign in to confirm you’re not a bot. Use --cookies" to YouTubeFailure.BOT_CHECK,
        "ERROR: [youtube] x: Sign in to confirm you're not a bot." to YouTubeFailure.BOT_CHECK,
        "ERROR: [youtube] x: The uploader has not made this video available in your country" to YouTubeFailure.GEO_BLOCKED,
        "ERROR: [youtube] x: Requested format is not available. Use --list-formats" to YouTubeFailure.FORMAT_UNAVAILABLE,
        "ERROR: [youtube] x: This live event will begin in 3 hours." to YouTubeFailure.LIVE,
        "ERROR: [youtube] x: Premieres in 2 days" to YouTubeFailure.LIVE,
        "ERROR: [youtube] x: This video is DRM protected" to YouTubeFailure.PROTECTED,
        "ERROR: unable to write data: [Errno 28] No space left on device" to YouTubeFailure.DISK_FULL,
        "ERROR: [youtube] x: Unable to download API page: ('Unable to connect to proxy', NewConnectionError" to YouTubeFailure.NETWORK,
        "ERROR: unable to download video data: HTTP Error 403: Forbidden" to YouTubeFailure.NETWORK,
        "ERROR: [download] Got error: The read operation timed out" to YouTubeFailure.NETWORK,
        "ERROR: Postprocessing: Conversion failed!" to YouTubeFailure.CONVERSION,
        "ERROR: something nobody has seen yet" to YouTubeFailure.UNKNOWN,
    ).forEach { (line, expected) ->
        test("$expected <- $line") {
            YtDlpErrorClassifier.classify(listOf("WARNING: noise", line), exitCode = 1).failure shouldBe expected
        }
    }

    test("a warning is not enough to pick a reason") {
        YtDlpErrorClassifier.classify(listOf("WARNING: Private video"), exitCode = 1)
            .failure shouldBe YouTubeFailure.UNKNOWN
    }

    test("the message keeps the cause but not the yt-dlp advice") {
        val message = YtDlpErrorClassifier.classify(
            listOf("ERROR: [youtube] abc: Sign in to confirm your age. Use --cookies-from-browser or --cookies"),
            exitCode = 1,
        ).message!!
        message shouldBe "Sign in to confirm your age."
        message shouldNotContain "--cookies"
    }

    test("only passing problems are worth another try") {
        YouTubeFailure.entries.filterNot { YouTubeException(it, "").isCritical() }.toSet() shouldBe
                setOf(YouTubeFailure.NETWORK, YouTubeFailure.UNKNOWN)
    }
})
