package com.svdatcore.datload.desktop.youtube.format

import com.svdatcore.datload.desktop.youtube.bigBuckBunnyJson
import com.svdatcore.datload.desktop.youtube.metadata.YouTubeVideoInfoParser
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

class YouTubeFormatOptionsTest : FunSpec({
    val info = YouTubeVideoInfoParser.parse(bigBuckBunnyJson())
    val options = YouTubeFormatOptions(info)

    test("offers every quality of the video, best first") {
        options.resolutionsFor(VideoContainer.MP4).map { it.label } shouldContainExactly
                listOf("2160p60", "1440p60", "1080p60", "720p60", "480p", "360p", "240p", "144p")
    }

    test("containers limited to H.264 stop where H.264 stops") {
        options.resolutionsFor(VideoContainer.MOV).first().label shouldBe "1080p60"
    }

    test("the size adds the picture and the sound") {
        options.estimateSize(YouTubeFormat.Video(VideoContainer.MP4, 1080)) shouldBe 282209171L + 10271496L
        options.estimateSize(YouTubeFormat.Video(VideoContainer.WEBM, 1080)) shouldBe 260930709L + 10206682L
    }

    test("without a limit the best quality is measured") {
        options.estimateSize(YouTubeFormat.Video(VideoContainer.MP4)) shouldBe 701544095L + 10271496L
    }

    test("a limit between two qualities takes the one below") {
        options.estimateSize(YouTubeFormat.Video(VideoContainer.MP4, 1000)) shouldBe 159981757L + 10271496L
    }

    test("the size of a sound is the size of its source") {
        options.estimateSize(YouTubeFormat.Audio(AudioCodec.M4A)) shouldBe 10271496L
        options.estimateSize(YouTubeFormat.Audio(AudioCodec.OPUS)) shouldBe 10206682L
    }

    test("nothing is promised when the video is unknown") {
        val empty = YouTubeFormatOptions(info.copy(streams = emptyList()))
        empty.resolutionsFor(VideoContainer.MP4).shouldBeEmpty()
        empty.estimateSize(YouTubeFormat.default).shouldBeNull()
    }

    test("a format the video does not have is brought back to one it has") {
        options.closestTo(YouTubeFormat.Video(VideoContainer.MOV, 2160)) shouldBe
                YouTubeFormat.Video(VideoContainer.MOV, 1080)
        options.closestTo(YouTubeFormat.Video(VideoContainer.MP4, 1000)) shouldBe
                YouTubeFormat.Video(VideoContainer.MP4, 720)
        val audio = YouTubeFormat.Audio(AudioCodec.MP3, 320)
        options.closestTo(audio) shouldBe audio
    }
})
