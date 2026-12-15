package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.datload.desktop.youtube.tools.ToolPackage
import com.svdatcore.datload.desktop.youtube.tools.ToolboxState
import com.svdatcore.datload.desktop.youtube.tools.YouTubeTool
import com.svdatcore.datload.resources.Res
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.mockk

class YouTubeComponentsMessageTest : FunSpec({
    val unit = TestUnits.sizeUnit.value
    fun toolPackage(tool: YouTubeTool, size: Long) = ToolPackage(tool, "owner/name", "asset", "program", null, size)
    fun messages(state: ToolboxState) =
        YouTubeComponentsMessage.of(state, unit).map { it as StringSource.FromStringResource }

    test("tells what will be downloaded, how much and from where before the user accepts") {
        val state = ToolboxState.Missing(
            listOf(toolPackage(YouTubeTool.YT_DLP, 1024 * 1024), toolPackage(YouTubeTool.FFMPEG, 1024 * 1024)),
            emptyList(),
        )
        val message = messages(state).single()
        message.value shouldBe Res.string.youtube_components_needed
        message.extraArgs["tools"] shouldBe "yt-dlp, FFmpeg"
        message.extraArgs["size"] shouldBe "2 MiB"
        YouTubeComponentsMessage.canInstall(state) shouldBe true
    }

    test("the reason of a failure comes first") {
        val state = ToolboxState.Missing(
            listOf(toolPackage(YouTubeTool.YT_DLP, 10)), emptyList(), lastError = "no connection",
        )
        messages(state).map { it.value } shouldContainExactly
                listOf(Res.string.youtube_components_failed, Res.string.youtube_components_needed)
        messages(state).first().extraArgs["reason"] shouldBe "no connection"
    }

    test("what the app can't install is left to the user") {
        val state = ToolboxState.Missing(emptyList(), listOf(YouTubeTool.FFMPEG))
        val message = messages(state).single()
        message.value shouldBe Res.string.youtube_components_to_install_yourself
        message.extraArgs["tools"] shouldBe "FFmpeg"
        YouTubeComponentsMessage.canInstall(state) shouldBe false
    }

    test("shows the progress") {
        val state = ToolboxState.Installing(YouTubeTool.JS_RUNTIME, 1024 * 1024, 4 * 1024 * 1024)
        messages(state).single().extraArgs shouldBe mapOf("tool" to "Deno", "received" to "1 MiB", "total" to "4 MiB")
        YouTubeComponentsMessage.canInstall(state) shouldBe false
    }

    test("says nothing when there is nothing to do") {
        messages(ToolboxState.Ready(mockk())).shouldBeEmpty()
        messages(ToolboxState.Unknown).shouldBeEmpty()
    }
})
