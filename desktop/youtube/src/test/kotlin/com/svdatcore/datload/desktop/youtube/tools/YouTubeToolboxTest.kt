package com.svdatcore.datload.desktop.youtube.tools

import com.svdatcore.core.util.platform.Arch
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.IOException

class YouTubeToolboxTest : FunSpec({
    val systemFfmpeg = File("/usr/bin/ffmpeg")
    val systemNode = JsRuntime(JsRuntime.Kind.NODE, File("/usr/bin/node"))

    class FakeInstaller(val failure: Exception? = null) : ToolInstallation {
        val installed = mutableMapOf<YouTubeTool, InstalledTool>()
        val updates = mutableListOf<YouTubeTool>()
        override fun find(toolPackage: ToolPackage) = installed[toolPackage.tool]
        override suspend fun install(toolPackage: ToolPackage, onProgress: (Long, Long) -> Unit): InstalledTool {
            failure?.let { throw it }
            onProgress(5, 10)
            return InstalledTool("v1", File("/tools/${toolPackage.executableName}"), checkedAt = 0)
                .also { installed[toolPackage.tool] = it }
        }

        override suspend fun updateIfNeeded(toolPackage: ToolPackage): InstalledTool? {
            updates += toolPackage.tool
            failure?.let { throw it }
            return installed[toolPackage.tool]
        }
    }

    class FakeFinder(
        val ytDlp: File? = null,
        val ffmpeg: File? = null,
        val runtime: JsRuntime? = null,
    ) : InstalledProgramFinder {
        override fun findYtDlp() = ytDlp
        override fun findFfmpeg() = ffmpeg
        override fun findJsRuntime() = runtime
    }

    fun toolbox(
        installer: ToolInstallation = FakeInstaller(),
        finder: InstalledProgramFinder = FakeFinder(),
        platform: Platform.Desktop = Platform.Desktop.Windows,
        now: () -> Long = { 0 },
        isPresent: (File) -> Boolean = { true },
    ) = YouTubeToolbox(ToolCatalog(platform, Arch.X64), installer, finder, now, isPresent)

    test("reuses what the computer already has and only asks for the rest") {
        val toolbox = toolbox(finder = FakeFinder(ffmpeg = systemFfmpeg, runtime = systemNode))
        toolbox.refresh()
        val state = toolbox.state.value.shouldBeInstanceOf<ToolboxState.Missing>()
        state.toInstall.map { it.tool } shouldBe listOf(YouTubeTool.YT_DLP)
        state.notProvided shouldBe emptyList()
    }

    test("nothing can be used before the installation") {
        val toolbox = toolbox()
        shouldThrow<YouTubeException> { toolbox.requireTools() }.failure shouldBe YouTubeFailure.MISSING_COMPONENTS
    }

    test("installing makes everything ready") {
        val toolbox = toolbox(finder = FakeFinder(ffmpeg = systemFfmpeg))
        toolbox.refresh()
        toolbox.install()
        val tools = toolbox.state.value.shouldBeInstanceOf<ToolboxState.Ready>().tools
        tools.ffmpeg shouldBe systemFfmpeg
        tools.jsRuntime.kind shouldBe JsRuntime.Kind.DENO
        toolbox.requireTools() shouldBe tools
    }

    test("a program removed by an antivirus has to be installed again") {
        val installer = FakeInstaller()
        val removed = mutableSetOf<File>()
        val toolbox = toolbox(
            installer, FakeFinder(ffmpeg = systemFfmpeg, runtime = systemNode), isPresent = { it !in removed },
        )
        toolbox.refresh()
        toolbox.install()
        removed += toolbox.requireTools().ytDlp
        installer.installed.clear()
        shouldThrow<YouTubeException> { toolbox.requireTools() }.failure shouldBe YouTubeFailure.MISSING_COMPONENTS
        toolbox.state.value.shouldBeInstanceOf<ToolboxState.Missing>().toInstall.map { it.tool } shouldBe
                listOf(YouTubeTool.YT_DLP)
    }

    test("a failed installation is reported and can be tried again") {
        val toolbox = toolbox(installer = FakeInstaller(IOException("no network")))
        toolbox.refresh()
        toolbox.install()
        val state = toolbox.state.value.shouldBeInstanceOf<ToolboxState.Missing>()
        state.lastError shouldBe "no network"
    }

    test("an unexpected error is reported too, the panel does not disappear") {
        val toolbox = toolbox(installer = FakeInstaller(IllegalStateException("refused")))
        toolbox.refresh()
        toolbox.install()
        toolbox.state.value.shouldBeInstanceOf<ToolboxState.Missing>().lastError shouldBe "refused"
    }

    test("what the application can't provide is named") {
        val toolbox = toolbox(platform = Platform.Desktop.MacOS)
        toolbox.refresh()
        toolbox.state.value.shouldBeInstanceOf<ToolboxState.Missing>().notProvided shouldBe listOf(YouTubeTool.FFMPEG)
    }

    test("yt-dlp is refreshed once its last check is old") {
        var time = 0L
        val installer = FakeInstaller()
        val toolbox = toolbox(installer, FakeFinder(ffmpeg = systemFfmpeg, runtime = systemNode), now = { time })
        toolbox.refresh()
        toolbox.install()
        toolbox.requireTools()
        installer.updates shouldBe emptyList()
        time = YouTubeToolbox.UPDATE_INTERVAL_MILLIS + 1
        toolbox.requireTools()
        installer.updates shouldBe listOf(YouTubeTool.YT_DLP)
    }

    test("a failed update keeps the version that works") {
        var time = 0L
        val working = FakeInstaller()
        val failing = object : ToolInstallation by working {
            override suspend fun updateIfNeeded(toolPackage: ToolPackage): InstalledTool? = throw IOException("offline")
        }
        val toolbox = toolbox(failing, FakeFinder(ffmpeg = systemFfmpeg, runtime = systemNode), now = { time })
        toolbox.refresh()
        toolbox.install()
        time = YouTubeToolbox.UPDATE_INTERVAL_MILLIS + 1
        toolbox.requireTools().ytDlp shouldBe File("/tools/yt-dlp.exe")
    }

    test("an update that fails for any other reason keeps it too") {
        var time = 0L
        val failing = object : ToolInstallation by FakeInstaller() {
            override suspend fun updateIfNeeded(toolPackage: ToolPackage): InstalledTool? = error("disappeared")
        }
        val toolbox = toolbox(failing, FakeFinder(ffmpeg = systemFfmpeg, runtime = systemNode), now = { time })
        toolbox.refresh()
        toolbox.install()
        time = YouTubeToolbox.UPDATE_INTERVAL_MILLIS + 1
        toolbox.requireTools().ytDlp shouldBe File("/tools/yt-dlp.exe")
    }

    test("an update that was interrupted is tried again") {
        var time = 0L
        var attempts = 0
        val interrupted = object : ToolInstallation by FakeInstaller() {
            override suspend fun updateIfNeeded(toolPackage: ToolPackage): InstalledTool? {
                attempts++
                throw CancellationException("paused")
            }
        }
        val toolbox = toolbox(interrupted, FakeFinder(ffmpeg = systemFfmpeg, runtime = systemNode), now = { time })
        toolbox.refresh()
        toolbox.install()
        time = YouTubeToolbox.UPDATE_INTERVAL_MILLIS + 1
        repeat(2) { shouldThrow<CancellationException> { toolbox.requireTools() } }
        attempts shouldBe 2
    }
})
