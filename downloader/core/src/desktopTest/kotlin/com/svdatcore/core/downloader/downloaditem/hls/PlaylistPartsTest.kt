package com.svdatcore.core.downloader.downloaditem.hls

import com.svdatcore.core.downloader.part.MediaSegment
import com.svdatcore.core.downloader.part.SegmentByteRange
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.lindstrom.m3u8.parser.MediaPlaylistParser
import io.lindstrom.m3u8.parser.ParsingMode
import kotlinx.serialization.json.Json

private fun partsOf(vararg lines: String): List<MediaSegment> {
    val header = listOf("#EXTM3U", "#EXT-X-VERSION:7", "#EXT-X-TARGETDURATION:4")
    val text = (header + lines + "#EXT-X-ENDLIST").joinToString("\n")
    return MediaPlaylistParser(ParsingMode.LENIENT).readPlaylist(text).toDownloadParts()
}

class PlaylistPartsTest : FunSpec({
    test("the segments of a .ts stream are the only parts") {
        partsOf("#EXT-X-MEDIA-SEQUENCE:5", "#EXTINF:4,", "a.ts", "#EXTINF:2.5,", "b.ts") shouldContainExactly listOf(
            MediaSegment(segmentIndex = 5, link = "a.ts", duration = 4.0),
            MediaSegment(segmentIndex = 6, link = "b.ts", duration = 2.5),
        )
    }

    test("the initialization segment of an fMP4 stream comes first, without adding time") {
        val parts = partsOf(
            "#EXT-X-MEDIA-SEQUENCE:5", "#EXT-X-MAP:URI=\"init.mp4\"", "#EXTINF:4,", "a.m4s", "#EXTINF:2.5,", "b.m4s",
        )

        parts shouldContainExactly listOf(
            MediaSegment(segmentIndex = 5, link = "init.mp4", duration = 0.0),
            MediaSegment(segmentIndex = 6, link = "a.m4s", duration = 4.0),
            MediaSegment(segmentIndex = 7, link = "b.m4s", duration = 2.5),
        )
        parts.sumOf { it.duration } shouldBe 6.5
    }

    test("the pieces of a single file are found, also when the playlist does not repeat where they start") {
        partsOf(
            "#EXT-X-MAP:URI=\"film.mp4\",BYTERANGE=\"100@0\"",
            "#EXTINF:4,", "#EXT-X-BYTERANGE:50@100", "film.mp4",
            "#EXTINF:4,", "#EXT-X-BYTERANGE:30", "film.mp4",
            "#EXTINF:4,", "#EXT-X-BYTERANGE:20", "film.mp4",
        ).map { it.link to it.byteRange } shouldContainExactly listOf(
            "film.mp4" to SegmentByteRange(from = 0, length = 100),
            "film.mp4" to SegmentByteRange(from = 100, length = 50),
            "film.mp4" to SegmentByteRange(from = 150, length = 30),
            "film.mp4" to SegmentByteRange(from = 180, length = 20),
        )
    }

    test("a piece of another file does not continue the previous one") {
        partsOf(
            "#EXTINF:4,", "#EXT-X-BYTERANGE:50@100", "a.ts",
            "#EXTINF:4,", "#EXT-X-BYTERANGE:30", "b.ts",
        ).last().byteRange shouldBe SegmentByteRange(from = 0, length = 30)
    }

    test("downloads saved by an older version can still be read") {
        val saved = """{"segmentIndex":3,"link":"a.ts","duration":4.0,"isCompleted":true,"length":12}"""

        val segment = Json.decodeFromString<MediaSegment>(saved)

        segment.isCompleted shouldBe true
        segment.byteRange.shouldBeNull()
    }
})
