package com.svdatcore.datload.desktop.youtube.tools

import com.svdatcore.core.util.platform.Arch
import com.svdatcore.core.util.platform.Platform
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

class ToolCatalogTest : FunSpec({
    test("picks the file made for this computer") {
        ToolCatalog(Platform.Desktop.Windows, Arch.X64).packageOf(YouTubeTool.YT_DLP)?.assetName shouldBe "yt-dlp.exe"
        ToolCatalog(Platform.Desktop.Windows, Arch.Arm64).packageOf(YouTubeTool.YT_DLP)?.assetName shouldBe "yt-dlp_arm64.exe"
        ToolCatalog(Platform.Desktop.Linux, Arch.X64).packageOf(YouTubeTool.YT_DLP)?.assetName shouldBe "yt-dlp_linux"
        ToolCatalog(Platform.Desktop.MacOS, Arch.Arm64).packageOf(YouTubeTool.JS_RUNTIME)?.assetName shouldBe
                "deno-aarch64-apple-darwin.zip"
    }

    test("FFmpeg is only provided on Windows, the other systems have a package manager for it") {
        ToolCatalog(Platform.Desktop.Windows, Arch.X64).packageOf(YouTubeTool.FFMPEG).shouldNotBeNull()
        ToolCatalog(Platform.Desktop.MacOS, Arch.Arm64).packageOf(YouTubeTool.FFMPEG).shouldBeNull()
        ToolCatalog(Platform.Desktop.Linux, Arch.X64).packageOf(YouTubeTool.FFMPEG).shouldBeNull()
    }

    test("nothing is offered for an unsupported processor") {
        YouTubeTool.entries.forEach {
            ToolCatalog(Platform.Desktop.Linux, Arch.Arm32).packageOf(it).shouldBeNull()
        }
    }
})
