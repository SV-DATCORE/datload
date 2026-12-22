package com.svdatcore.datload.desktop.utils

import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import java.io.File
import java.util.concurrent.TimeUnit

class InternetFileMarkTest : FunSpec({
    /** asked to Windows itself rather than to Java, which has written it */
    fun markOf(file: File): String {
        val script = "Get-Content -LiteralPath \$env:MARKED_FILE -Stream Zone.Identifier -Raw -ErrorAction SilentlyContinue"
        val process = ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command", script)
            .apply { environment()["MARKED_FILE"] = file.path }
            .start()
        val answer = process.inputStream.bufferedReader().readText()
        process.waitFor(30, TimeUnit.SECONDS) shouldBe true
        return answer.trim()
    }

    test("Windows knows that the file comes from the Internet").config(enabled = Platform.isWindows()) {
        val file = tempdir().resolve("été & [1].exe").apply { writeText("content") }
        file.setLastModified(1_600_000_000_000)
        markOf(file) shouldBe ""
        InternetFileMark.putOn(file)
        InternetFileMark.putOn(file)
        markOf(file) shouldBe InternetFileMark.CONTENT.trim()
        file.readText() shouldBe "content"
        file.lastModified() shouldBe 1_600_000_000_000
    }

    test("a missing file is not a failure") {
        val file = tempdir().resolve("gone.zip")
        InternetFileMark.putOn(file)
        file.exists() shouldBe false
    }
})
