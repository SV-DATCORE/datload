package com.svdatcore.datload.updateapplier

import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import java.io.File
import java.util.concurrent.TimeUnit

class UpdateInstallerByWindowsExecutableTest : FunSpec({
    context("starts the installer in a folder named").config(enabled = Platform.isWindows()) {
        listOf("Datload", "Jean Dupont", "Tom & Léa", "Tom&Léa", "Apps (x86)", "%TEMP%").forEach { name ->
            test(name) {
                val installer = tempdir().resolve(name).resolve("Datload_1.1.0_windows_x64.exe")
                // it accepts the same option, and its exit code proves that it has started
                File(System.getenv("SystemRoot"), "System32/cmd.exe").copyTo(installer)

                val process = UpdateInstallerByWindowsExecutable(installer).prepare().start()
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
