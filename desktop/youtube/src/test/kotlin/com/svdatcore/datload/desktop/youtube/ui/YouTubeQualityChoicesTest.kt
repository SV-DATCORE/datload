package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.datload.desktop.youtube.format.AudioCodec
import com.svdatcore.datload.desktop.youtube.format.VideoContainer
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormatOptions
import com.svdatcore.datload.desktop.youtube.videoInfo
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

class YouTubeQualityChoicesTest : FunSpec({
    // 1080p and 480p
    val options = YouTubeFormatOptions(videoInfo())
    val mp4 = YouTubeFormat.Video(VideoContainer.MP4)

    test("offers what the video has, and tells what the best quality is") {
        YouTubeQualityChoices.of(mp4, options) shouldContainExactly listOf(
            YouTubeQualityChoice(mp4, YouTubeFormatLabels.resolution(null, "1080p")),
            YouTubeQualityChoice(mp4.copy(maxResolution = 1080), YouTubeFormatLabels.resolution(1080)),
            YouTubeQualityChoice(mp4.copy(maxResolution = 480), YouTubeFormatLabels.resolution(480)),
        )
    }

    test("offers the usual qualities while the video is unknown") {
        val choices = YouTubeQualityChoices.of(mp4, options = null)
        choices.map { (it.format as YouTubeFormat.Video).maxResolution } shouldContainExactly
                listOf(null, 4320, 2160, 1440, 1080, 720, 480, 360, 240, 144)
        choices.first().label shouldBe YouTubeFormatLabels.resolution(null)
    }

    test("a quality the list does not have is still shown") {
        YouTubeQualityChoices.of(mp4.copy(maxResolution = 900), options = null)
            .map { (it.format as YouTubeFormat.Video).maxResolution } shouldContainExactly
                listOf(null, 4320, 2160, 1440, 1080, 900, 720, 480, 360, 240, 144)
    }

    test("a video without any usable size keeps the usual qualities") {
        val empty = YouTubeFormatOptions(videoInfo(streams = emptyList()))
        YouTubeQualityChoices.of(mp4, empty).size shouldBe 10
    }

    test("a sound that is converted has bit rates, the others are kept as they are") {
        val mp3 = YouTubeFormat.Audio(AudioCodec.MP3, 320)
        YouTubeQualityChoices.of(mp3, options) shouldContainExactly
                listOf(null, 320, 256, 192, 128).map {
                    YouTubeQualityChoice(mp3.copy(bitrateKbps = it), YouTubeFormatLabels.bitrate(it))
                }
        YouTubeQualityChoices.of(YouTubeFormat.Audio(AudioCodec.FLAC), options).shouldBeEmpty()
    }

    test("the selected choice is the one the video can really give") {
        YouTubeQualityChoices.selected(mp4.copy(maxResolution = 2160), options)?.format shouldBe mp4.copy(maxResolution = 1080)
        YouTubeQualityChoices.selected(mp4.copy(maxResolution = 2160), null)?.format shouldBe mp4.copy(maxResolution = 2160)
        YouTubeQualityChoices.selected(YouTubeFormat.Audio(AudioCodec.WAV), options) shouldBe null
    }
})
