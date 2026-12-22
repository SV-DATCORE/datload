package com.svdatcore.datload.shared.util

import com.svdatcore.core.util.FileNameValidator
import com.svdatcore.core.util.platform.Platform
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class FilenameFixerTest : FunSpec({
    val platforms = listOf(
        Platform.Desktop.Windows, Platform.Desktop.MacOS, Platform.Desktop.Linux, Platform.Android,
    )

    test("a fixed name is always accepted") {
        val names = listOf(
            "film.mp4", "a/b.mp4", "a\\b?.mp4", "12:30 \"HD\" <1>|2*.mkv", "a\u0000b", "a\tb\n", ".", "..", "....", "etc. .",
            "con", "NUL.txt", "aux .mp4", "con" + " ".repeat(300) + "a", "con." + "a".repeat(251),
            "a".repeat(255), "a".repeat(300) + ".mp4", "é".repeat(200) + ".mp4", "影".repeat(100), "🎬".repeat(150) + ".mkv",
            "a".repeat(300) + "." + "b".repeat(300), "." + "a".repeat(300), "a".repeat(10_000),
        )
        platforms.forEach { platform ->
            names.forEach { name ->
                val fixed = FilenameFixer.fix(name, platform)
                withClue("$platform: $name gives $fixed") {
                    (fixed.isEmpty() || FileNameValidator.isValidFileName(fixed, platform)) shouldBe true
                }
            }
        }
    }

    test("a legal name is not changed") {
        listOf("film.mp4", "Été (1080p).mkv", ".hidden", "a".repeat(200) + ".mp4").forEach { name ->
            platforms.forEach { FilenameFixer.fix(name, it) shouldBe name }
        }
        FilenameFixer.fix("what? 12:30.", Platform.Desktop.Linux) shouldBe "what? 12:30."
        FilenameFixer.fix("what? 12:30.", Platform.Android) shouldBe "what? 12:30."
    }

    test("what the platform refuses is replaced") {
        FilenameFixer.fix("what? 12:30.", Platform.Desktop.Windows) shouldBe "what_ 12_30"
        FilenameFixer.fix("what? 12:30.", Platform.Desktop.MacOS) shouldBe "what? 12_30."
        FilenameFixer.fix("con.mp4", Platform.Desktop.Windows) shouldBe "con_.mp4"
    }

    test("a name which is too long keeps its extension") {
        platforms.forEach { FilenameFixer.fix("a".repeat(300) + ".mp4", it) shouldBe "a".repeat(196) + ".mp4" }
    }
})
