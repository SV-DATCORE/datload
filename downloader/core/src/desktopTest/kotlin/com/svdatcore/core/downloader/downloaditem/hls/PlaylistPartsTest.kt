package com.svdatcore.core.downloader.downloaditem.hls

import com.svdatcore.core.downloader.part.MediaSegment
import com.svdatcore.core.downloader.part.MediaSegments
import com.svdatcore.core.downloader.part.Parts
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

        val parts = Json.decodeFromString<Parts>("""{"type":"mediaSegments","list":[$saved]}""")

        parts shouldBe MediaSegments(listOf(segment))
        (parts as MediaSegments).playlistLink.shouldBeNull()
    }

    fun tsParts(folder: String, count: Int) = partsOf(
        *(0..<count).flatMap { listOf("#EXTINF:4,", "/$folder/$it.ts") }.toTypedArray()
    )

    fun List<MediaSegment>.completed(vararg indexes: Int) = mapIndexed { index, part ->
        if (index in indexes) part.copy(isCompleted = true, length = 10, current = 10) else part
    }

    test("a new playlist changes the links and keeps what is downloaded") {
        tsParts("old", count = 3).completed(0, 2).updatedTo(tsParts("new", count = 3)) shouldContainExactly
                tsParts("new", count = 3).completed(0, 2)
    }

    test("what was received of a segment which is not completed is not kept") {
        val old = tsParts("old", count = 1).map { it.copy(current = 5, length = 10) }

        old.updatedTo(tsParts("new", count = 1)) shouldContainExactly tsParts("new", count = 1)
    }

    test("the segments are the ones of the new playlist, even if it has more or less of them") {
        val old = tsParts("old", count = 3).completed(0, 1, 2)

        old.updatedTo(tsParts("new", count = 5)) shouldContainExactly tsParts("new", count = 5).completed(0, 1, 2)
        old.updatedTo(tsParts("new", count = 2)) shouldContainExactly tsParts("new", count = 2).completed(0, 1)
    }

    test("nothing is kept when a segment has another duration") {
        val new = partsOf("#EXTINF:4,", "/new/0.ts", "#EXTINF:3,", "/new/1.ts")

        tsParts("old", count = 2).completed(0).updatedTo(new) shouldContainExactly new
    }

    fun singleFileParts(link: String, secondLength: Int) = partsOf(
        "#EXT-X-MAP:URI=\"$link\",BYTERANGE=\"100@0\"",
        "#EXTINF:4,", "#EXT-X-BYTERANGE:50@100", link,
        "#EXTINF:4,", "#EXT-X-BYTERANGE:$secondLength", link,
    )

    test("the pieces of a single file are kept, with its initialization segment, when they are at the same place") {
        val old = singleFileParts("old.mp4", secondLength = 30).completed(0, 1)

        old.updatedTo(singleFileParts("new.mp4", secondLength = 30)) shouldContainExactly
                singleFileParts("new.mp4", secondLength = 30).completed(0, 1)
    }

    test("nothing is kept when the pieces are at another place: it is another quality") {
        val new = singleFileParts("new.mp4", secondLength = 40)

        singleFileParts("old.mp4", secondLength = 30).completed(0, 1).updatedTo(new) shouldContainExactly new
    }

    test("two readings of a playlist have the same segments when only their links are different") {
        val parts = tsParts("old", count = 3).completed(0)

        parts.hasSameSegmentsAs(tsParts("new", count = 3)) shouldBe true
        parts.hasSameSegmentsAs(tsParts("new", count = 2)) shouldBe false
        parts.hasSameSegmentsAs(tsParts("new", count = 4)) shouldBe false
        parts.hasSameSegmentsAs(tsParts("new", count = 3).map { it.copy(segmentIndex = it.segmentIndex + 1) }) shouldBe
                false
        parts.hasSameSegmentsAs(tsParts("new", count = 3).map { it.copy(duration = 2.0) }) shouldBe false
        singleFileParts("old.mp4", secondLength = 30)
            .hasSameSegmentsAs(singleFileParts("new.mp4", secondLength = 40)) shouldBe false
    }

    test("nothing is kept when the new playlist has an initialization segment and the old one has none") {
        val new = partsOf("#EXT-X-MAP:URI=\"init.mp4\"", "#EXTINF:4,", "a.m4s", "#EXTINF:4,", "b.m4s")

        tsParts("old", count = 2).completed(0, 1).updatedTo(new) shouldContainExactly new
    }
})
