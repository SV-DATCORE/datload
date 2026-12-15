package com.svdatcore.datload.desktop.youtube

import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import com.svdatcore.datload.desktop.youtube.format.AudioCodec
import com.svdatcore.datload.desktop.youtube.format.VideoContainer
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.desktop.youtube.link.YouTubeLink
import com.svdatcore.datload.desktop.youtube.metadata.MediaHostProbe
import com.svdatcore.datload.desktop.youtube.tools.SystemToolFinder
import com.svdatcore.datload.desktop.youtube.tools.YouTubeTools
import com.svdatcore.datload.desktop.youtube.ytdlp.SystemCommandRunner
import com.svdatcore.datload.desktop.youtube.ytdlp.YouTubeDownloadEvent
import com.svdatcore.datload.desktop.youtube.ytdlp.YtDlpEngine
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.toList
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory

/**
 * Downloads a 19-second public clip in every format, with the programs of this computer. It needs the network, so it
 * only runs when asked:
 *
 * ./gradlew :desktop:youtube:test --tests "*YouTubeLiveTest" -Ddatload.youtube.live=true
 * and -Ddatload.youtube.ytdlp=/path/to/yt-dlp when yt-dlp is not on the PATH. ffmpeg and ffprobe must be there.
 */
class YouTubeLiveTest : FunSpec({
    val isEnabled = System.getProperty("datload.youtube.live").toBoolean()
    val link = requireNotNull(YouTubeLink.parse("https://www.youtube.com/watch?v=jNQXAC9IVRw"))

    fun findTools(): YouTubeTools {
        val finder = SystemToolFinder(executableSuffix = if (Platform.isWindows()) ".exe" else "")
        return YouTubeTools(
            ytDlp = requireNotNull(System.getProperty("datload.youtube.ytdlp")?.let(::File) ?: finder.findYtDlp()),
            ffmpeg = requireNotNull(finder.findFfmpeg()),
            jsRuntime = requireNotNull(finder.findJsRuntime()),
        )
    }

    val engine by lazy {
        val tools = findTools()
        YtDlpEngine({ tools }, SystemCommandRunner(), isReachable = MediaHostProbe(), environment = { emptyMap() })
    }

    fun probe(file: File): List<String> {
        val process = ProcessBuilder(
            "ffprobe", "-v", "error", "-show_entries", "stream=codec_name", "-of", "csv=p=0", file.path,
        ).redirectErrorStream(true).start()
        val codecs = process.inputStream.bufferedReader().readLines().map { it.trim(',', ' ') }.filter { it.isNotEmpty() }
        process.waitFor(30, TimeUnit.SECONDS) shouldBe true
        return codecs
    }

    suspend fun download(format: YouTubeFormat, check: (File, List<String>) -> Unit) {
        val folder = createTempDirectory("datload-live").toFile()
        try {
            val events = engine.download(link, format, folder, speedLimit = 0).toList()
            val file = (events.last() as YouTubeDownloadEvent.Finished).file
            withClue("$format -> ${file.name}, ${file.length()} bytes") {
                file.extension shouldBe format.fileExtension
                file.length() shouldBeGreaterThan 10_000
                check(file, probe(file))
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    test("reads the title, the length and the qualities").config(enabled = isEnabled) {
        val info = engine.fetchInfo(link)
        info.title shouldBe "Me at the zoo"
        info.durationSeconds?.toInt() shouldBe 19
        info.streams.any { it.hasVideo } shouldBe true
        info.streams.any { it.hasAudio } shouldBe true
    }

    VideoContainer.entries.forEach { container ->
        test("downloads a video as ${container.label}").config(enabled = isEnabled) {
            download(YouTubeFormat.Video(container, maxResolution = 240)) { _, codecs ->
                // at least a picture and a sound
                withClue(codecs) { (codecs.size >= 2) shouldBe true }
            }
        }
    }

    AudioCodec.entries.forEach { codec ->
        test("downloads the sound as ${codec.label}").config(enabled = isEnabled) {
            val expected = when (codec) {
                AudioCodec.MP3 -> "mp3"
                AudioCodec.M4A, AudioCodec.AAC -> "aac"
                AudioCodec.OPUS -> "opus"
                AudioCodec.FLAC -> "flac"
                AudioCodec.WAV -> "pcm_s16le"
                AudioCodec.VORBIS -> "vorbis"
                AudioCodec.ALAC -> "alac"
            }
            download(YouTubeFormat.Audio(codec, codec.bitratesKbps.lastOrNull())) { _, codecs ->
                // the cover comes after the sound, as another stream
                codecs.first() shouldBe expected
            }
        }
    }
})
