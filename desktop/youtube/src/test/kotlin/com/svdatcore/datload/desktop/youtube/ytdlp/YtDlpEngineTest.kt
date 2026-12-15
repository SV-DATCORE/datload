package com.svdatcore.datload.desktop.youtube.ytdlp

import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import com.svdatcore.datload.desktop.youtube.bigBuckBunnyJson
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.desktop.youtube.link.YouTubeLink
import com.svdatcore.datload.desktop.youtube.tools.JsRuntime
import com.svdatcore.datload.desktop.youtube.tools.YouTubeTools
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

class YtDlpEngineTest : FunSpec({
    val link = YouTubeLink.parse("https://youtu.be/aqz-KE-bpKQ")!!
    val tools = YouTubeTools(File("yt-dlp"), File("ffmpeg"), JsRuntime(JsRuntime.Kind.NODE, File("node")))

    class FakeRunner(
        val metadata: List<CommandEvent> = listOf(
            CommandEvent.Line(bigBuckBunnyJson().replace("\n", ""), isError = false),
            CommandEvent.Exit(0),
        ),
        val download: (List<String>) -> List<CommandEvent> = { emptyList() },
    ) : CommandRunner {
        val commands = mutableListOf<List<String>>()
        val environments = mutableListOf<Map<String, String>>()
        override fun run(command: List<String>, environment: Map<String, String>): Flow<CommandEvent> = flow {
            commands += command
            environments += environment
            val events = if ("--dump-json" in command) metadata else download(command)
            events.forEach { emit(it) }
        }
    }

    fun out(text: String) = CommandEvent.Line(text, isError = false)
    fun err(text: String) = CommandEvent.Line(text, isError = true)
    fun List<String>.valueOf(option: String) = get(indexOf(option) + 1)
    fun json(path: String) = "\"${path.replace("\\", "\\\\")}\""

    fun engine(
        runner: CommandRunner,
        now: () -> Long = { 0 },
        reachable: (String) -> Boolean = { true },
        environment: Map<String, String> = emptyMap(),
    ) = YtDlpEngine({ tools }, runner, reachable, { environment }, now)

    test("the same video is only asked once, until the answer is old or forgotten") {
        var time = 0L
        val runner = FakeRunner()
        val engine = engine(runner, now = { time })
        repeat(2) { engine.fetchInfo(link).title shouldContain "Big Buck Bunny" }
        runner.commands shouldHaveSize 1
        time += YtDlpEngine.INFO_LIFETIME_MILLIS + 1
        engine.fetchInfo(link)
        runner.commands shouldHaveSize 2
        engine.forget(link)
        engine.fetchInfo(link)
        runner.commands shouldHaveSize 3
    }

    test("a question already asked goes on when the one who asked has changed its mind") {
        val answer = bigBuckBunnyJson().replace("\n", "")
        var programs = 0
        val runner = object : CommandRunner {
            override fun run(command: List<String>, environment: Map<String, String>) = flow {
                programs++
                delay(100)
                emit(out(answer))
                emit(CommandEvent.Exit(0))
            }
        }
        val engine = engine(runner)
        coroutineScope {
            val first = launch { engine.fetchInfo(link) }
            delay(30)
            first.cancel()
            engine.fetchInfo(link).title shouldContain "Big Buck Bunny"
        }
        programs shouldBe 1
    }

    test("a refusal is not kept: the next question is a new one") {
        val runner = FakeRunner(metadata = listOf(err("ERROR: [youtube] x: Private video"), CommandEvent.Exit(1)))
        val engine = engine(runner)
        repeat(2) { shouldThrow<YouTubeException> { engine.fetchInfo(link) } }
        runner.commands shouldHaveSize 2
    }

    test("a long list of links does not start dozens of programs at once") {
        val running = MutableStateFlow(0)
        var highest = 0
        val answer = bigBuckBunnyJson().replace("\n", "")
        val runner = object : CommandRunner {
            override fun run(command: List<String>, environment: Map<String, String>) = flow {
                running.update { it + 1 }
                highest = maxOf(highest, running.value)
                delay(30)
                emit(out(answer))
                emit(CommandEvent.Exit(0))
                running.update { it - 1 }
            }
        }
        val engine = engine(runner)
        coroutineScope {
            (0..9).forEach { number ->
                launch { engine.fetchInfo(YouTubeLink.parse("https://youtu.be/0123456789$number")!!) }
            }
        }
        highest shouldBe 3
    }

    test("a program that never answers is stopped, it does not block the next questions") {
        var isStopped = false
        val runner = object : CommandRunner {
            override fun run(command: List<String>, environment: Map<String, String>): Flow<CommandEvent> = flow {
                try {
                    awaitCancellation()
                } finally {
                    isStopped = true
                }
            }
        }
        val engine = YtDlpEngine({ tools }, runner, { true }, { emptyMap() }, requestTimeout = 50.milliseconds)
        shouldThrow<YouTubeException> { engine.fetchInfo(link) }.failure shouldBe YouTubeFailure.NETWORK
        isStopped shouldBe true
    }

    test("a program that can't be started is not a problem of YouTube") {
        val blocked = object : CommandRunner {
            override fun run(command: List<String>, environment: Map<String, String>): Flow<CommandEvent> = flow {
                throw ProgramStartException(command.first(), IOException("CreateProcess error=225"))
            }
        }
        val error = shouldThrow<YouTubeException> { engine(blocked).fetchInfo(link) }
        error.failure shouldBe YouTubeFailure.COMPONENT_BLOCKED
        error.isCritical() shouldBe true
    }

    test("a refusal from YouTube is translated") {
        val runner = FakeRunner(metadata = listOf(err("ERROR: [youtube] x: Private video"), CommandEvent.Exit(1)))
        shouldThrow<YouTubeException> { engine(runner).fetchInfo(link) }.failure shouldBe YouTubeFailure.PRIVATE
    }

    test("a download reports its progress, its conversion and its file") {
        val work = tempdir()
        val media = work.resolve("media.mp4")
        val runner = FakeRunner {
            media.writeText("video")
            listOf(
                out("""DATLOAD_PLAN {"requested_formats.:.filesize": [80, 20]}"""),
                out("""DATLOAD_PROGRESS {"status":"finished","downloaded_bytes":80,"total_bytes":80,"filename":"v"}"""),
                out("""DATLOAD_PROGRESS {"status":"downloading","downloaded_bytes":5,"total_bytes":20,"filename":"a"}"""),
                err("""DATLOAD_POST {"status":"started","postprocessor":"Merger"}"""),
                out("DATLOAD_FILE ${json(media.absolutePath)}"),
                CommandEvent.Exit(0),
            )
        }
        engine(runner).download(link, YouTubeFormat.default, work, speedLimit = 0).toList() shouldBe listOf(
            YouTubeDownloadEvent.Transferring(0, 100),
            YouTubeDownloadEvent.Transferring(80, 100),
            YouTubeDownloadEvent.Transferring(85, 100),
            YouTubeDownloadEvent.Converting,
            YouTubeDownloadEvent.Finished(media),
        )
    }

    test("preparing the cover before the download is not the final conversion") {
        val work = tempdir()
        val media = work.resolve("media.mp3")
        val runner = FakeRunner {
            media.writeText("sound")
            listOf(
                err("""DATLOAD_POST {"status":"started","postprocessor":"ThumbnailsConvertor"}"""),
                out("""DATLOAD_PLAN {"filesize": 10}"""),
                err("""DATLOAD_POST {"status":"started","postprocessor":"ExtractAudio"}"""),
                out("""DATLOAD_PROGRESS {"status":"finished","downloaded_bytes":10,"total_bytes":10,"filename":"a"}"""),
                err("""DATLOAD_POST {"status":"started","postprocessor":"Metadata"}"""),
                out("DATLOAD_FILE ${json(media.absolutePath)}"),
                CommandEvent.Exit(0),
            )
        }
        engine(runner).download(link, YouTubeFormat.default, work, speedLimit = 0).toList() shouldBe listOf(
            YouTubeDownloadEvent.Transferring(0, 10),
            YouTubeDownloadEvent.Converting,
            YouTubeDownloadEvent.Finished(media),
        )
    }

    test("the info file uses the backup server when the first one is down") {
        val work = tempdir()
        var infoFile = ""
        val runner = FakeRunner { command ->
            infoFile = File(command.valueOf("--load-info-json")).readText()
            listOf(CommandEvent.Exit(1))
        }
        shouldThrow<YouTubeException> {
            engine(runner, reachable = { "sn-bbbb" in it }).download(link, YouTubeFormat.default, work, 0).toList()
        }
        infoFile shouldContain "rr4---sn-bbbb.googlevideo.com"
        infoFile shouldNotContain "rr2---sn-aaaa.googlevideo.com"
    }

    test("yt-dlp can't start again from the page, it would forget the backup server") {
        val work = tempdir()
        var infoFile = ""
        val runner = FakeRunner { command ->
            infoFile = File(command.valueOf("--load-info-json")).readText()
            listOf(CommandEvent.Exit(1))
        }
        shouldThrow<YouTubeException> { engine(runner).download(link, YouTubeFormat.default, work, 0).toList() }
        infoFile shouldNotContain "\"webpage_url\""
        infoFile shouldContain "\"original_url\""
    }

    test("a file outside the work folder is refused") {
        val work = tempdir()
        val outside = tempdir().resolve("media.mp4").apply { writeText("x") }
        val runner = FakeRunner { listOf(out("DATLOAD_FILE ${json(outside.absolutePath)}"), CommandEvent.Exit(0)) }
        shouldThrow<YouTubeException> {
            engine(runner).download(link, YouTubeFormat.default, work, 0).toList()
        }.failure shouldBe YouTubeFailure.CONVERSION
    }

    test("a success without any file is a failure") {
        val runner = FakeRunner { listOf(CommandEvent.Exit(0)) }
        shouldThrow<YouTubeException> {
            engine(runner).download(link, YouTubeFormat.default, tempdir(), 0).toList()
        }.failure shouldBe YouTubeFailure.CONVERSION
    }

    test("a live stream is refused before anything is downloaded") {
        val live = """{"id":"aqz-KE-bpKQ","title":"t","is_live":true,"formats":[]}"""
        val runner = FakeRunner(metadata = listOf(out(live), CommandEvent.Exit(0)))
        shouldThrow<YouTubeException> {
            engine(runner).download(link, YouTubeFormat.default, tempdir(), 0).toList()
        }.failure shouldBe YouTubeFailure.LIVE
        runner.commands.filter { "--load-info-json" in it }.shouldBeEmpty()
    }

    test("behind a proxy the servers are not tested directly") {
        val tested = mutableListOf<String>()
        val runner = FakeRunner { listOf(CommandEvent.Exit(1)) }
        shouldThrow<YouTubeException> {
            engine(runner, reachable = { tested += it; false }, environment = mapOf("HTTPS_PROXY" to "http://proxy:1"))
                .download(link, YouTubeFormat.default, tempdir(), 0).toList()
        }
        tested.shouldBeEmpty()
        runner.environments.all { it["HTTPS_PROXY"] == "http://proxy:1" } shouldBe true
    }
})
