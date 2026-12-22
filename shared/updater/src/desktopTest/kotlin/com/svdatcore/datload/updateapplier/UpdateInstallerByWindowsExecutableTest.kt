package com.svdatcore.datload.updateapplier

import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import java.io.File
import java.util.concurrent.TimeUnit

class UpdateInstallerByWindowsExecutableTest : FunSpec({
    test("tells the installer what the app does afterwards") {
        fun optionsFor(afterUpdate: AfterUpdate) =
            UpdateInstallerByWindowsExecutable(File("Datload.exe")).prepare(afterUpdate).command().drop(1)

        optionsFor(AfterUpdate.OpenWindow) shouldBe listOf("/S")
        optionsFor(AfterUpdate.StayInBackground) shouldBe listOf("/S", "/BACKGROUND")
        optionsFor(AfterUpdate.StayClosed) shouldBe listOf("/S", "/STAYCLOSED")
    }

    context("while the installer writes the files").config(enabled = Platform.isWindows()) {
        fun startInstaller(command: String) = ProcessBuilder("cmd.exe", "/c", command).start()
        fun Process.stopsApp(canStopApp: () -> Boolean) =
            with(UpdateInstallerByWindowsExecutable(File("Datload.exe"))) { stopsAppOrIsStopped(canStopApp) }

        test("stops it as soon as the user needs the app") {
            // it ends when it can read a line, so never by itself
            val installer = startInstaller("set /p line=")
            var checks = 0
            installer.stopsApp { ++checks < 3 } shouldBe false
            checks shouldBe 3
            installer.isAlive shouldBe false
        }

        test("reports its failure") {
            shouldThrow<IllegalStateException> { startInstaller("exit 2").stopsApp { true } }
            startInstaller("exit 0").stopsApp { true } shouldBe true
        }
    }

    context("starts the installer in a folder named").config(enabled = Platform.isWindows()) {
        listOf("Datload", "Jean Dupont", "Tom & Léa", "Tom&Léa", "Apps (x86)", "%TEMP%").forEach { name ->
            test(name) {
                val installer = tempdir().resolve(name).resolve("Datload_1.1.0_windows_x64.exe")
                // it accepts the same option, and its exit code proves that it has started
                File(System.getenv("SystemRoot"), "System32/cmd.exe").copyTo(installer)

                val process = UpdateInstallerByWindowsExecutable(installer).prepare(AfterUpdate.OpenWindow).start()
                process.outputStream.bufferedWriter().use { it.write("exit 7\r\n") }

                check(process.waitFor(60, TimeUnit.SECONDS)) {
                    process.destroyForcibly()
                    "the installer doesn't end"
                }
                process.exitValue() shouldBe 7
            }
        }
    }
})
