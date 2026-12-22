package com.svdatcore.core.util

import com.svdatcore.core.util.platform.Platform
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File

class FileNameValidatorTest : FunSpec({
    val windows = Platform.Desktop.Windows
    val mac = Platform.Desktop.MacOS
    val linux = Platform.Desktop.Linux
    val android = Platform.Android
    val everywhere = listOf(windows, mac, linux, android)

    fun platformsAccepting(name: String) = everywhere.filter { FileNameValidator.isValidFileName(name, it) }

    test("ordinary names are accepted everywhere") {
        listOf("film.mp4", "Été (1080p) [HD].mkv", "archive.tar.gz", ".hidden", "no extension", "影片.mp4", "a".repeat(255))
            .forEach { platformsAccepting(it) shouldBe everywhere }
    }

    test("what can't be a file name is refused everywhere") {
        listOf("", ".", "..", "a/b.mp4", "/", "a\u0000.mp4", "a".repeat(256))
            .forEach { platformsAccepting(it) shouldBe emptyList() }
    }

    test("what only Windows refuses") {
        listOf(
            "a<b.mp4", "a>b.mp4", "Film \"HD\".mp4", "a|b", "what?.mp4", "a*", "a\\b", "a\tb.mp4",
            "etc.", "film ", "...", "NUL", "con.mp4", "Aux .txt", "com1.tar.gz", "LPT²",
        ).forEach { platformsAccepting(it) shouldBe listOf(mac, linux, android) }
        listOf("console.mp4", "nullable", "com10.txt", "com0", "a.con").forEach { platformsAccepting(it) shouldBe everywhere }
    }

    test("a colon is only legal on Linux and Android") {
        platformsAccepting("12:30.mp4") shouldBe listOf(linux, android)
    }

    test("Linux and Android limit the bytes of the name") {
        platformsAccepting("é".repeat(127)) shouldBe everywhere
        platformsAccepting("é".repeat(128)) shouldBe listOf(windows, mac)
    }

    test("the files of the current folder change nothing") {
        val existing = File(".").canonicalFile.listFiles().orEmpty().first { it.name.any(Char::isLetter) }.name
        val otherCase = existing.map { if (it.isUpperCase()) it.lowercaseChar() else it.uppercaseChar() }.joinToString("")

        FileNameValidator.isValidFileName(existing) shouldBe true
        FileNameValidator.isValidFileName(otherCase) shouldBe true
    }
})
