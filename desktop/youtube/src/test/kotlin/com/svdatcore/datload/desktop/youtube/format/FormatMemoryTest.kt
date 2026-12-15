package com.svdatcore.datload.desktop.youtube.format

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json

class FormatMemoryTest : FunSpec({
    val mkv = YouTubeFormat.Video(VideoContainer.MKV, 720)
    val flac = YouTubeFormat.Audio(AudioCodec.FLAC)

    test("starts with a video, and MP3 for the sound") {
        val memory = FormatMemory()
        memory.selected shouldBe YouTubeFormat.default
        memory.video shouldBe YouTubeFormat.default
        memory.audio shouldBe YouTubeFormat.Audio(AudioCodec.MP3)
    }

    test("going from video to sound and back finds the previous choices again") {
        val memory = FormatMemory().remember(mkv).remember(flac)
        memory.selected shouldBe flac
        memory.video shouldBe mkv
        memory.remember(memory.video).selected shouldBe mkv
        memory.remember(memory.video).audio shouldBe flac
    }

    test("survives a restart of the application") {
        val memory = FormatMemory().remember(mkv).remember(flac)
        Json.decodeFromString<FormatMemory>(Json.encodeToString(FormatMemory.serializer(), memory)) shouldBe memory
    }

    test("every kind of file can be chosen, at its best quality") {
        YouTubeFormat.fileTypes shouldHaveSize VideoContainer.entries.size + AudioCodec.entries.size
        YouTubeFormat.fileTypes shouldContainAll listOf(YouTubeFormat.Audio(AudioCodec.MP3), YouTubeFormat.default)
        mkv.fileType shouldBe YouTubeFormat.Video(VideoContainer.MKV)
        flac.fileType shouldBe flac
    }

    test("changing the kind of file keeps the quality when it still means something") {
        mkv.withFileType(YouTubeFormat.default) shouldBe YouTubeFormat.Video(VideoContainer.MP4, 720)
        mkv.withFileType(flac) shouldBe flac
        val mp3 = YouTubeFormat.Audio(AudioCodec.MP3, 192)
        mp3.withFileType(YouTubeFormat.Audio(AudioCodec.VORBIS)) shouldBe YouTubeFormat.Audio(AudioCodec.VORBIS, 192)
        mp3.withFileType(flac) shouldBe flac
    }
})
