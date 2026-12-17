package com.svdatcore.datload.desktop.youtube.ytdlp

import com.svdatcore.datload.desktop.youtube.format.AudioCodec
import com.svdatcore.datload.desktop.youtube.format.VideoContainer
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.desktop.youtube.link.YouTubeLink
import com.svdatcore.datload.desktop.youtube.tools.JsRuntime
import com.svdatcore.datload.desktop.youtube.tools.YouTubeTools
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import java.io.File

class YtDlpArgumentsTest : FunSpec({
    val tools = YouTubeTools(
        ytDlp = File("bin/yt-dlp.exe"),
        ffmpeg = File("bin/ffmpeg.exe"),
        jsRuntime = JsRuntime(JsRuntime.Kind.DENO, File("bin/deno.exe")),
    )
    val link = YouTubeLink.parse("https://youtu.be/aqz-KE-bpKQ")!!
    fun download(format: YouTubeFormat, speedLimit: Long = 0) = YtDlpArguments.download(
        tools = tools,
        format = format,
        infoFile = File("work/info.json"),
        workFolder = File("work"),
        speedLimit = speedLimit,
    )

    fun List<String>.valueOf(option: String) = get(indexOf(option) + 1)

    test("never reads the user's yt-dlp config nor plugins") {
        listOf(YtDlpArguments.metadata(tools, link), download(YouTubeFormat.default)).forEach {
            it shouldContainAll listOf("--ignore-config", "--no-plugin-dirs", "--no-playlist")
        }
    }

    test("points to the tools chosen by the application") {
        val arguments = download(YouTubeFormat.default)
        arguments.first() shouldBe tools.ytDlp.absolutePath
        arguments.valueOf("--ffmpeg-location") shouldBe tools.ffmpeg.absolutePath
        arguments.valueOf("--js-runtimes") shouldBe "deno:${tools.jsRuntime.executable.absolutePath}"
    }

    test("metadata only receives the canonical link, after the end of options marker") {
        YtDlpArguments.metadata(tools, link).takeLast(2) shouldBe
                listOf("--", "https://www.youtube.com/watch?v=aqz-KE-bpKQ")
    }

    test("a download starts from the info file that was already fetched") {
        download(YouTubeFormat.default).valueOf("--load-info-json") shouldBe File("work/info.json").absolutePath
    }

    test("the resolution is a sorting preference, so vertical videos work too") {
        val arguments = download(YouTubeFormat.Video(VideoContainer.MP4, maxResolution = 720))
        arguments.valueOf("-S") shouldBe "res:720,fps,vcodec:h264,acodec:aac"
        arguments.valueOf("--merge-output-format") shouldBe "mp4"
        arguments.valueOf("--remux-video") shouldBe "mp4"
    }

    test("without a resolution the best one is kept") {
        download(YouTubeFormat.Video(VideoContainer.MKV)).valueOf("-S") shouldBe "res,fps"
    }

    test("containers limited to H.264 ask for H.264 streams") {
        listOf(VideoContainer.MOV, VideoContainer.FLV, VideoContainer.AVI).forEach { container ->
            val selector = download(YouTubeFormat.Video(container)).valueOf("-f")
            selector.split('/').all { "[vcodec^=avc1]" in it } shouldBe true
        }
    }

    test("AVI needs a real conversion, the others only change container") {
        download(YouTubeFormat.Video(VideoContainer.AVI)).let {
            it.valueOf("--recode-video") shouldBe "avi"
            it shouldNotContain "--remux-video"
        }
        download(YouTubeFormat.Video(VideoContainer.MOV)).valueOf("--remux-video") shouldBe "mov"
    }

    test("the index of an MP4 is only moved once, when the title is added") {
        listOf(VideoContainer.MP4, VideoContainer.MOV).forEach {
            val arguments = download(YouTubeFormat.Video(it))
            arguments.valueOf("--postprocessor-args") shouldBe "Merger+ffmpeg_o:-movflags 0"
            arguments shouldContain "--embed-metadata"
        }
        listOf(VideoContainer.MKV, VideoContainer.WEBM).forEach {
            download(YouTubeFormat.Video(it)) shouldNotContain "--postprocessor-args"
        }
    }

    test("every audio codec extracts the sound with its yt-dlp name") {
        AudioCodec.entries.forEach { codec ->
            val arguments = download(YouTubeFormat.Audio(codec))
            arguments shouldContain "--extract-audio"
            arguments.valueOf("--audio-format") shouldBe if (codec == AudioCodec.AAC) "m4a" else codec.ytDlpName
            arguments.valueOf("--audio-quality") shouldBe "0"
        }
    }

    test("a raw AAC file is taken out of the M4A yt-dlp makes") {
        download(YouTubeFormat.Audio(AudioCodec.AAC)).valueOf("--remux-video") shouldBe "aac"
        AudioCodec.entries.filter { it != AudioCodec.AAC }.forEach {
            download(YouTubeFormat.Audio(it)) shouldNotContain "--remux-video"
        }
    }

    test("ALAC is asked to ffmpeg, yt-dlp forgets it and would lose quality") {
        download(YouTubeFormat.Audio(AudioCodec.ALAC)).valueOf("--postprocessor-args") shouldBe
                "ExtractAudio+ffmpeg_o:-acodec alac"
        AudioCodec.entries.filter { it != AudioCodec.ALAC }.forEach {
            download(YouTubeFormat.Audio(it)) shouldNotContain "--postprocessor-args"
        }
    }

    test("a bitrate is sent in kilobits") {
        download(YouTubeFormat.Audio(AudioCodec.MP3, bitrateKbps = 192)).valueOf("--audio-quality") shouldBe "192K"
    }

    test("M4A and Opus start from a stream that already has the right codec") {
        download(YouTubeFormat.Audio(AudioCodec.M4A)).valueOf("-f") shouldBe "ba[acodec^=mp4a]/ba/b"
        download(YouTubeFormat.Audio(AudioCodec.OPUS)).valueOf("-f") shouldBe "ba[acodec^=opus]/ba/b"
    }

    test("the cover is only embedded where the file can hold it") {
        AudioCodec.entries.associateWith {
            "--embed-thumbnail" in download(YouTubeFormat.Audio(it))
        } shouldBe AudioCodec.entries.associateWith { it != AudioCodec.AAC && it != AudioCodec.WAV }
    }

    test("a speed limit is only sent when there is one") {
        download(YouTubeFormat.default) shouldNotContain "--limit-rate"
        download(YouTubeFormat.default, speedLimit = 500_000).valueOf("--limit-rate") shouldBe "500000"
    }
})
