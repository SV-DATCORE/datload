package com.svdatcore.datload.desktop.youtube.ytdlp

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

// the lines below were printed by yt-dlp 2026.08.19
class YtDlpOutputParserTest : FunSpec({
    test("reads the plan of a video with separate sound") {
        YtDlpOutputParser.parse(
            """DATLOAD_PLAN {"requested_formats.:.filesize": [433081, 309288], "requested_formats.:.filesize_approx": [433080, 309287], "filesize_approx": 742369, "ext": "mp4", "format_id": "133+140"}"""
        ) shouldBe YtDlpOutput.Plan(totalBytes = 742369)
    }

    test("reads the plan of a single stream") {
        YtDlpOutputParser.parse(
            """DATLOAD_PLAN {"filesize": 252182, "filesize_approx": 252180, "ext": "webm", "format_id": "251"}"""
        ) shouldBe YtDlpOutput.Plan(totalBytes = 252182)
    }

    test("falls back to the approximate size of a stream") {
        YtDlpOutputParser.parse(
            """DATLOAD_PLAN {"requested_formats.:.filesize": [null, 100], "requested_formats.:.filesize_approx": [50, 99]}"""
        ) shouldBe YtDlpOutput.Plan(totalBytes = 150)
    }

    test("an unknown size stays unknown") {
        YtDlpOutputParser.parse(
            """DATLOAD_PLAN {"requested_formats.:.filesize": [null, 100], "ext": "mp4"}"""
        ) shouldBe YtDlpOutput.Plan(totalBytes = null)
    }

    test("reads the progress of one file") {
        YtDlpOutputParser.parse(
            """DATLOAD_PROGRESS {"status": "downloading", "downloaded_bytes": 130048, "total_bytes": 433081, "speed": 492446.5, "eta": 0, "filename": "C:\\work\\media.f133.mp4"}"""
        ) shouldBe YtDlpOutput.Progress(
            fileName = "C:\\work\\media.f133.mp4",
            downloadedBytes = 130048,
            totalBytes = 433081,
            isFinished = false,
        )
    }

    test("a file that was already there counts as fully downloaded") {
        YtDlpOutputParser.parse(
            """DATLOAD_PROGRESS {"status": "finished", "total_bytes": 433081, "filename": "media.f133.mp4"}"""
        ) shouldBe YtDlpOutput.Progress("media.f133.mp4", 433081, 433081, isFinished = true)
    }

    test("reads fractional estimates of fragmented streams") {
        YtDlpOutputParser.parse(
            """DATLOAD_PROGRESS {"status": "downloading", "downloaded_bytes": 10, "total_bytes_estimate": 99.7, "filename": "a"}"""
        ) shouldBe YtDlpOutput.Progress("a", 10, 99, isFinished = false)
    }

    test("reads the conversion steps and the final file") {
        YtDlpOutputParser.parse(
            """DATLOAD_POST {"status": "started", "postprocessor": "Merger"}"""
        ) shouldBe YtDlpOutput.PostProcessing("Merger")
        YtDlpOutputParser.parse(
            """DATLOAD_FILE "C:\\work\\media.mp4""""
        ) shouldBe YtDlpOutput.FinalFile("C:\\work\\media.mp4")
    }

    test("ignores everything else, broken lines included") {
        listOf(
            "",
            "[youtube] Extracting URL",
            "DATLOAD_PROGRESS {broken",
            "DATLOAD_PROGRESS []",
            "DATLOAD_POST {\"status\": \"finished\", \"postprocessor\": \"Merger\"}",
            "DATLOAD_FILE null",
        ).forEach { YtDlpOutputParser.parse(it).shouldBeNull() }
    }
})

class TransferProgressTest : FunSpec({
    fun progress(file: String, downloaded: Long, total: Long?, finished: Boolean = false) =
        YtDlpOutput.Progress(file, downloaded, total, finished)

    test("adds the picture and the sound together") {
        val result = TransferProgress()
            .withPlan(YtDlpOutput.Plan(300))
            .withProgress(progress("video", 200, 200, finished = true))
            .withProgress(progress("audio", 25, 100))
        result.downloadedBytes shouldBe 225
        result.totalBytes shouldBe 300
    }

    test("a later line replaces the previous one for the same file") {
        TransferProgress()
            .withProgress(progress("video", 10, 100))
            .withProgress(progress("video", 60, 100))
            .downloadedBytes shouldBe 60
    }

    test("without a plan the total is what the files announce") {
        TransferProgress().withProgress(progress("video", 10, 100)).totalBytes shouldBe 100
    }

    test("the total never falls under what was already received") {
        TransferProgress()
            .withPlan(YtDlpOutput.Plan(50))
            .withProgress(progress("video", 80, null))
            .totalBytes shouldBe 80
    }
})
