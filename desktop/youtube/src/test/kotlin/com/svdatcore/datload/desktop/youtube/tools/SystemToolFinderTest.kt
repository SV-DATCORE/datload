package com.svdatcore.datload.desktop.youtube.tools

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.io.File

class SystemToolFinderTest : FunSpec({
    fun program(folder: File, name: String) = folder.resolve("$name.exe").apply {
        writeText("")
        setExecutable(true)
    }

    fun finder(vararg folders: String, versions: Map<String, String> = emptyMap()) = SystemToolFinder(
        searchPath = folders.joinToString(File.pathSeparator),
        executableSuffix = ".exe",
        readVersion = { versions[it.nameWithoutExtension] },
    )

    test("finds FFmpeg only when FFprobe is next to it") {
        val folder = tempdir()
        val ffmpeg = program(folder, "ffmpeg")
        finder(folder.path).findFfmpeg().shouldBeNull()
        program(folder, "ffprobe")
        finder(folder.path).findFfmpeg() shouldBe ffmpeg
    }

    test("prefers Deno, then a recent Node") {
        val folder = tempdir()
        val node = program(folder, "node")
        finder(folder.path, versions = mapOf("node" to "v26.12.1")).findJsRuntime() shouldBe
                JsRuntime(JsRuntime.Kind.NODE, node)
        val deno = program(folder, "deno")
        finder(folder.path, versions = mapOf("node" to "v26.12.1", "deno" to "deno 2.9.9 (stable)"))
            .findJsRuntime() shouldBe JsRuntime(JsRuntime.Kind.DENO, deno)
    }

    test("ignores versions yt-dlp can't use") {
        val folder = tempdir()
        program(folder, "node")
        program(folder, "deno")
        finder(folder.path, versions = mapOf("node" to "v20.1.0", "deno" to "deno 1.46.3")).findJsRuntime().shouldBeNull()
        finder(folder.path, versions = emptyMap()).findJsRuntime().shouldBeNull()
    }

    test("never looks in a relative folder") {
        val folder = tempdir()
        program(folder, "yt-dlp")
        finder(".", "", "bin").findYtDlp().shouldBeNull()
        finder(".", folder.path).findYtDlp() shouldBe folder.resolve("yt-dlp.exe")
    }
})
