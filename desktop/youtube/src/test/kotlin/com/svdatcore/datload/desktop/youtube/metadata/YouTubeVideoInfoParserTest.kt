package com.svdatcore.datload.desktop.youtube.metadata

import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import com.svdatcore.datload.desktop.youtube.bigBuckBunnyJson
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe

class YouTubeVideoInfoParserTest : FunSpec({
    val info = YouTubeVideoInfoParser.parse(bigBuckBunnyJson())

    test("reads what the window shows") {
        info.videoId shouldBe "aqz-KE-bpKQ"
        info.title shouldBe "Big Buck Bunny 60fps 4K - Official Blender Foundation Short Film"
        info.author shouldBe "Blender"
        info.durationSeconds shouldBe 635.0
        info.isLive shouldBe false
    }

    test("separates picture and sound and forgets the storyboards") {
        val ids = info.streams.map { it.formatId }
        ids shouldNotContain "sb0"
        ids shouldContain "299"
        info.streams.first { it.formatId == "299" }.run {
            hasVideo shouldBe true
            hasAudio shouldBe false
            resolution shouldBe 1080
            label shouldBe "1080p60"
            sizeBytes shouldBe 282209171
        }
        info.streams.first { it.formatId == "140" }.run {
            hasVideo shouldBe false
            hasAudio shouldBe true
        }
    }

    test("a vertical video is measured on its short side") {
        val vertical = """{"id":"aaaaaaaaaaa","title":"t","formats":[
            {"format_id":"1","vcodec":"avc1.1","acodec":"none","width":1080,"height":1920,"format_note":"1080p","fps":30}
        ]}"""
        YouTubeVideoInfoParser.parse(vertical).streams.single().run {
            resolution shouldBe 1080
            label shouldBe "1080p"
        }
    }

    test("a wide video keeps the name YouTube gives it") {
        val wide = """{"id":"aaaaaaaaaaa","title":"t","formats":[
            {"format_id":"1","vcodec":"vp9","acodec":"none","width":1920,"height":800,"format_note":"1080p","fps":24}
        ]}"""
        YouTubeVideoInfoParser.parse(wide).streams.single().run {
            resolution shouldBe 800
            label shouldBe "1080p"
        }
    }

    test("a running live stream is flagged") {
        YouTubeVideoInfoParser.parse("""{"id":"aaaaaaaaaaa","title":"t","live_status":"is_live","formats":[]}""")
            .isLive shouldBe true
    }

    listOf("", "null", "[]", "{", """{"title":"no id"}""", """{"id":"../../evil","title":"t"}""").forEach { json ->
        test("refuses <$json>") {
            shouldThrow<YouTubeException> { YouTubeVideoInfoParser.parse(json) }.failure shouldBe YouTubeFailure.UNKNOWN
        }
    }
})
