package com.svdatcore.datload.updateapplier

import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Runs the real script on real folders. Only the names of the programs are changed, so that the script can't stop a
 * Datload that is open on this computer.
 */
class WindowsUpdaterScriptTest : FunSpec({
    val appName = "DatloadTest${UUID.randomUUID().toString().take(8)}"
    val script = checkNotNull(
        WindowsUpdaterScriptTest::class.java.getResource("/com/svdatcore/datload/updater/updater_windows.bat")
    ).readText().replace("=Datload", "=$appName")

    class Scene(val root: File) {
        val installation = root.resolve("installation")
        val update = root.resolve("update/Datload")
        val log = root.resolve("update_log.txt")

        fun install() = apply {
            installation.write("$appName.exe", "old")
            installation.write("app/old.jar", "old")
            installation.write("runtime/old.dll", "old")
            installation.write(".datload/settings.json", "mine")
            installation.write("notes.txt", "mine")
        }

        fun prepareUpdate() = apply {
            update.mkdirs()
            // a program of Windows that closes at once, the script starts it as if it was the app
            File(System.getenv("SystemRoot"), "System32/rundll32.exe").copyTo(update.resolve("$appName.exe"))
            update.write("app/new.jar", "new")
        }

        fun run(scriptToRun: String = script, afterUpdate: AfterUpdate = AfterUpdate.OpenWindow): Int {
            val process = WindowsUpdaterScript.prepare(
                script = scriptToRun,
                scriptFolder = root.resolve("script").apply { mkdirs() },
                updateFolder = update,
                installationFolder = installation,
                logFile = log,
                afterUpdate = afterUpdate,
            ).start()
            check(process.waitFor(60, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                "the script doesn't end: ${log.readText()}"
            }
            return process.exitValue()
        }

        private fun File.write(path: String, content: String) {
            resolve(path).apply { parentFile.mkdirs() }.writeText(content)
        }
    }

    context("updates the app in a folder named").config(enabled = Platform.isWindows()) {
        listOf(
            "Datload",
            "Jean Dupont",
            "Hélène Çağla",
            "Tom & Léa",
            "Apps (x86)",
            "100% moi",
            "%TEMP%",
            "a^b!c",
        ).forEach { name ->
            test(name) {
                val scene = Scene(tempdir().resolve(name)).install().prepareUpdate()

                scene.run() shouldBe 0

                scene.installation.resolve("$appName.exe").length() shouldNotBe "old".length.toLong()
                scene.installation.resolve("app/new.jar").readText() shouldBe "new"
                scene.installation.resolve("app/old.jar").exists() shouldBe false
                scene.installation.resolve("runtime").exists() shouldBe false
                scene.installation.resolve(".datload/settings.json").readText() shouldBe "mine"
                scene.installation.resolve("notes.txt").readText() shouldBe "mine"
                scene.installation.resolve(".datload-old").exists() shouldBe false
                scene.update.exists() shouldBe false
            }
        }
    }

    test("puts the old version back when the update can't be copied").config(enabled = Platform.isWindows()) {
        val scene = Scene(tempdir().resolve("Tom & Léa (x86)")).install().prepareUpdate()
        // Windows refuses to replace a file that is read only
        scene.update.resolve("library.dll").writeText("new")
        val library = scene.installation.resolve("library.dll").apply { writeText("old") }
        library.setReadOnly() shouldBe true
        // the old version must start again
        scene.update.resolve("$appName.exe").copyTo(scene.installation.resolve("$appName.exe"), overwrite = true)

        val result = scene.run()
        library.setWritable(true) // the folder of the test is deleted at the end

        result shouldBe 5
        scene.installation.resolve("app/old.jar").readText() shouldBe "old"
        scene.installation.resolve("app/new.jar").exists() shouldBe false
        scene.installation.resolve("runtime/old.dll").readText() shouldBe "old"
        scene.installation.resolve("$appName.exe").exists() shouldBe true
        scene.installation.resolve("notes.txt").readText() shouldBe "mine"
        scene.installation.resolve(".datload-old").exists() shouldBe false
        scene.update.resolve("app/new.jar").readText() shouldBe "new"
    }

    context("starts the new version, or not, as the app has asked").config(enabled = Platform.isWindows()) {
        listOf(
            AfterUpdate.OpenWindow to "$appName.exe\"",
            AfterUpdate.StayInBackground to "$appName.exe\" --background",
            AfterUpdate.StayClosed to null,
        ).forEach { (afterUpdate, end) ->
            test(afterUpdate.name) {
                val scene = Scene(tempdir().resolve("Tom & Léa")).install().prepareUpdate()

                scene.run(afterUpdate = afterUpdate) shouldBe 0

                scene.installation.resolve("app/new.jar").readText() shouldBe "new"
                val started = scene.log.readLines().firstOrNull { it.startsWith("starting ") }?.trimEnd()
                started?.substringAfterLast('\\') shouldBe end
            }
        }
    }

    test("says when the new version doesn't start").config(enabled = Platform.isWindows()) {
        val scene = Scene(tempdir().resolve("Jean Dupont")).install().prepareUpdate()
        scene.run(script.replace("start \"\" /D", "cmd /d /c exit 1")) shouldBe 6
    }

    test("keeps the installed app when the update is empty").config(enabled = Platform.isWindows()) {
        val scene = Scene(tempdir().resolve("Jean Dupont")).install()
        scene.update.mkdirs()

        scene.run() shouldBe 3

        scene.installation.resolve("$appName.exe").readText() shouldBe "old"
        scene.installation.resolve("app/old.jar").readText() shouldBe "old"
    }
})
