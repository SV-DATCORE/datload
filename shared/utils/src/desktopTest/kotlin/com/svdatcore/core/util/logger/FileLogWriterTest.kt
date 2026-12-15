package com.svdatcore.core.util.logger

import co.touchlab.kermit.Severity
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.delay
import okio.Path.Companion.toOkioPath
import java.io.File
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class FileLogWriterTest : FunSpec({
    fun writerOf(file: File, maxSize: Long = 1024 * 1024) = FileLogWriter(
        FileLogWriterConfig(logFile = file.toOkioPath(), maxSize = maxSize)
    )

    fun FileLogWriter.write(message: String, throwable: Throwable? = null) {
        log(Severity.Info, message, "test", throwable)
    }

    test("keeps the messages of the previous session") {
        val file = tempdir().resolve("log/AppLog.log")
        writerOf(file).write("crash", IllegalStateException("the reason"))
        eventually(5.seconds) { file.readText() shouldContain "the reason" }

        writerOf(file).write("second session")

        eventually(5.seconds) { file.readText() shouldContain "second session" }
        file.readText() shouldContain "the reason"
    }

    test("archives a big file instead of growing forever") {
        val file = tempdir().resolve("AppLog.log").apply { writeText("x".repeat(2000)) }
        val archive = file.resolveSibling("AppLog.log.old").apply { writeText("older") }

        writerOf(file, maxSize = 1024).write("hello")

        // the file is not read before that, Windows can't move a file that is open
        eventually(5.seconds) { archive.length() shouldBe 2000 }
        archive.readText() shouldBe "x".repeat(2000)
        eventually(5.seconds) { file.readText() shouldContain "hello" }
        file.length() shouldBeLessThan 1000
    }

    test("still writes when the big file can't be archived") {
        val file = tempdir().resolve("AppLog.log").apply { writeText("x".repeat(2000)) }
        // a folder that is not empty can't be replaced
        file.resolveSibling("AppLog.log.old/kept.txt").apply { parentFile.mkdirs() }.writeText("kept")

        writerOf(file, maxSize = 1024).write("hello")

        eventually(5.seconds) { file.readText() shouldContain "hello" }
    }

    test("a process that says nothing doesn't touch the file") {
        val file = tempdir().resolve("AppLog.log").apply { writeText("x".repeat(2000)) }
        writerOf(file, maxSize = 1024)
        delay(300)
        file.length() shouldBe 2000
    }

    test("writes again after a temporary problem") {
        // a folder has the name of the file for a moment
        val file = tempdir().resolve("AppLog.log").apply { mkdirs() }
        val writer = writerOf(file)
        writer.write("lost")
        delay(300)
        file.delete() shouldBe true

        writer.write("hello")

        eventually(5.seconds) { file.readText() shouldContain "hello" }
    }

    test("never blocks the app when the file can't be written") {
        // a folder has the name of the file
        val file = tempdir().resolve("AppLog.log").apply { mkdirs() }
        val writer = writerOf(file, maxSize = Long.MAX_VALUE)
        measureTime {
            repeat(5_000) { writer.write("message $it") }
        }.inWholeSeconds shouldBeLessThan 5
    }
})
