package com.svdatcore.datload.desktop.youtube.format

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json

class YouTubeFormatTest : FunSpec({
    test("the file extension follows the container or the codec") {
        YouTubeFormat.Video(VideoContainer.MKV).fileExtension shouldBe "mkv"
        YouTubeFormat.Audio(AudioCodec.MP3).fileExtension shouldBe "mp3"
        YouTubeFormat.Audio(AudioCodec.VORBIS).fileExtension shouldBe "ogg"
        YouTubeFormat.Audio(AudioCodec.ALAC).fileExtension shouldBe "m4a"
    }

    test("a format survives serialization") {
        val formats = listOf(
            YouTubeFormat.Video(VideoContainer.WEBM, maxResolution = 720),
            YouTubeFormat.Audio(AudioCodec.MP3, bitrateKbps = 320),
        )
        formats.forEach { format ->
            val json = Json.encodeToString(YouTubeFormat.serializer(), format)
            Json.decodeFromString(YouTubeFormat.serializer(), json) shouldBe format
        }
    }
})

class YouTubeFileNameTest : FunSpec({
    val mp4 = YouTubeFormat.Video(VideoContainer.MP4)
    val mp3 = YouTubeFormat.Audio(AudioCodec.MP3)

    test("keeps accents and removes what a file system refuses") {
        YouTubeFileName.create("Été : l'hymne / \"live\" <1>?", mp3) shouldBe "Été l'hymne live 1.mp3"
    }

    test("never ends with a dot or a space before the extension") {
        YouTubeFileName.create("Suite... ", mp4) shouldBe "Suite.mp4"
    }

    test("falls back to a neutral name when nothing is left") {
        YouTubeFileName.create("???", mp4) shouldBe "YouTube.mp4"
    }

    test("avoids the names Windows reserves") {
        YouTubeFileName.create("CON", mp4) shouldBe "CON_.mp4"
        // Windows only looks at what comes before the first dot
        YouTubeFileName.create("nul.x", mp4) shouldBe "nul_.x.mp4"
        YouTubeFileName.create("COM¹ .part 2", mp4) shouldBe "COM¹_.part 2.mp4"
        YouTubeFileName.create("CONIN$", mp4) shouldBe "CONIN${'$'}_.mp4"
        YouTubeFileName.create("Con Air", mp4) shouldBe "Con Air.mp4"
        YouTubeFileName.create("Auxerre. Nul", mp4) shouldBe "Auxerre. Nul.mp4"
    }

    test("limits the length without cutting an emoji in half") {
        val name = YouTubeFileName.create("\uD83C\uDFB5".repeat(300), mp3)
        (name.length <= 160) shouldBe true
        name.removeSuffix(".mp3").last().isLowSurrogate() shouldBe true
    }

    test("switching format only changes the extension") {
        YouTubeFileName.switchFormat("Ma chanson v1.2.mp4", mp4, mp3) shouldBe "Ma chanson v1.2.mp3"
    }

    test("switching format appends the extension when the name had another one") {
        YouTubeFileName.switchFormat("Ma chanson v1.2", mp4, mp3) shouldBe "Ma chanson v1.2.mp3"
    }

    test("switching format leaves a name that already has the right extension") {
        YouTubeFileName.switchFormat("Ma chanson.mp3", mp4, mp3) shouldBe "Ma chanson.mp3"
    }

    test("an empty name stays empty when the format changes") {
        YouTubeFileName.switchFormat("", mp4, mp3) shouldBe ""
    }

    test("a download added without its title gets a name that can be replaced later") {
        val placeholder = YouTubeFileName.placeholder("aqz-KE-bpKQ", mp3)
        placeholder shouldBe "YouTube aqz-KE-bpKQ.mp3"
        YouTubeFileName.ensureValid("watch?v=aqz-KE-bpKQ", "aqz-KE-bpKQ", mp3) shouldBe placeholder
        YouTubeFileName.ensureValid("", "aqz-KE-bpKQ", mp3) shouldBe placeholder
    }

    test("a name chosen by someone is kept and gets the right extension") {
        YouTubeFileName.ensureValid("Ma chanson.MP3", "aqz-KE-bpKQ", mp3) shouldBe "Ma chanson.mp3"
        YouTubeFileName.ensureValid("a/b", "aqz-KE-bpKQ", mp3) shouldBe "a b.mp3"
    }
})
