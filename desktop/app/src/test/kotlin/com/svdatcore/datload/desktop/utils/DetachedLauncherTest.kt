package com.svdatcore.datload.desktop.utils

import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

class DetachedLauncherTest : FunSpec({
    context("starts a program of Windows in a folder named").config(enabled = Platform.isWindows()) {
        listOf("Datload", "Jean Dupont", "L'ami", "L\u2019ami de Léa", "Tom & \$HOME").forEach { name ->
            test(name) {
                val folder = tempdir().resolve(name).apply { mkdirs() }
                val program = File(System.getenv("SystemRoot"), "System32/cmd.exe").copyTo(folder.resolve("app.exe"))

                val launcher = DetachedLauncher.wmiProcess(program, listOf("/c", "mkdir", "started here")).start()

                launcher.waitFor(60, TimeUnit.SECONDS) shouldBe true
                launcher.exitValue() shouldBe 0
                // the program runs on its own, in its folder
                eventually(60.seconds) { folder.resolve("started here").isDirectory shouldBe true }
                // it holds its folder until its end, and the folder is deleted after the test
                eventually(60.seconds) { program.delete() shouldBe true }
            }
        }
    }
})
