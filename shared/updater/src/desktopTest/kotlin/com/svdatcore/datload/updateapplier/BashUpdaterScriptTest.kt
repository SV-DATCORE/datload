package com.svdatcore.datload.updateapplier

import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import com.svdatcore.datload.TestBash
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

private val appName = "DatloadTest${UUID.randomUUID().toString().take(8)}"

/**
 * What changes between the two scripts.
 * @param findsProcesses the command that gives the processes of a program
 * @param folder the last folder of the installation
 */
private enum class UnixSystem(
    val script: String,
    val findsProcesses: String,
    val folder: String,
    val program: String,
    val libraries: String,
    val oldVersion: String,
) {
    Linux("updater_linux.sh", "pidof", "installation", "bin/$appName", "lib", ".datload-old"),
    MacOS(
        "updater_macos.sh", "pgrep", "Datload.app", "Contents/MacOS/$appName", "Contents/app", "../.Datload.app.old"
    );

    /** Only the names of the programs are changed, so that the script can't stop a Datload that is open on this computer. */
    fun readScript() = checkNotNull(
        BashUpdaterScriptTest::class.java.getResource("/com/svdatcore/datload/updater/$script")
    ).readText().replace("=\"Datload", "=\"$appName")
}

/**
 * Runs the real scripts of Linux and macOS on real folders, on every computer that has a bash.
 */
class BashUpdaterScriptTest : FunSpec({
    class Scene(val system: UnixSystem, private val root: File, commands: File) {
        val bash = TestBash(commands)
        val installation = root.resolve(system.folder)
        val update = root.resolve("update/Datload")
        val oldVersion = installation.resolve(system.oldVersion)
        val log = root.resolve("update_log.txt")
        private val started = root.resolve("started.txt")

        /** the version that the script has started, null when it has started nothing */
        val startedVersion get() = started.takeIf { it.exists() }?.readText()?.trim()

        init {
            bash.replaceCommand(system.findsProcesses, "exit 1")
            // `open` gives to the app what follows --args
            bash.replaceCommand("open", "app=\"$1\"; shift; if [ \"$1\" = --args ]; then shift; fi; \"\$app/${UnixSystem.MacOS.program}\" \"$@\"")
            installation.writeVersion("old")
            installation.write(".datload/settings.json", "mine")
            installation.write("notes.txt", "mine")
        }

        fun prepareUpdate() = apply { update.writeVersion("new") }

        fun run(afterUpdate: AfterUpdate = AfterUpdate.OpenWindow): Int {
            val process = BashUpdaterScript.prepare(
                script = system.readScript(),
                scriptFolder = root.resolve("script").apply { mkdirs() },
                updateFolder = update,
                installationFolder = installation,
                logFile = log,
                afterUpdate = afterUpdate,
            )
            process.environment()["STARTED"] = started.invariantSeparatorsPath
            return bash.run(process)
        }

        fun shouldHaveTheOldVersion() {
            startedVersion shouldBe "old"
            installation.resolve("${system.libraries}/old.jar").readText() shouldBe "old"
            installation.resolve("${system.libraries}/new.jar").exists() shouldBe false
            oldVersion.exists() shouldBe false
            shouldHaveTheFilesOfTheUser()
        }

        fun shouldHaveTheNewVersion() {
            startedVersion shouldBe "new"
            installation.resolve("${system.libraries}/new.jar").readText() shouldBe "new"
            installation.resolve("${system.libraries}/old.jar").exists() shouldBe false
            oldVersion.exists() shouldBe false
            update.exists() shouldBe false
            shouldHaveTheFilesOfTheUser()
        }

        private fun shouldHaveTheFilesOfTheUser() {
            installation.resolve(".datload/settings.json").readText() shouldBe "mine"
            installation.resolve("notes.txt").readText() shouldBe "mine"
        }

        private fun File.writeVersion(version: String) {
            write(system.program, "#!/bin/sh\necho $version \$* > \"\$STARTED\"\n").setExecutable(true)
            write("${system.libraries}/$version.jar", version)
        }
    }

    UnixSystem.entries.forEach { system ->
        context(system.name).config(enabled = TestBash.path != null) {
            fun scene(name: String = "Jean Dupont") = Scene(system, tempdir().resolve(name), tempdir())

            context("updates the app in a folder named") {
                val names = listOf(
                    "Datload",
                    "Jean Dupont",
                    "Hélène Çağla",
                    "Tom & Léa",
                    "100% moi",
                    "the \$HOME of `whoami`",
                    "l'app $(whoami)",
                )
                // Windows refuses it
                val otherNames = if (Platform.isWindows()) emptyList() else listOf("my \"app\"")
                (names + otherNames).forEach { name ->
                    test(name) {
                        val scene = scene(name).prepareUpdate()

                        scene.run() shouldBe 0

                        scene.shouldHaveTheNewVersion()
                    }
                }
            }

            test("starts the new version in the background") {
                val scene = scene().prepareUpdate()
                scene.run(AfterUpdate.StayInBackground) shouldBe 0
                scene.startedVersion shouldBe "new --background"
            }

            test("does not start the new version when the user has quit the app") {
                val scene = scene().prepareUpdate()
                scene.run(AfterUpdate.StayClosed) shouldBe 0
                scene.startedVersion shouldBe null
                scene.installation.resolve("${system.libraries}/new.jar").readText() shouldBe "new"
            }

            test("does not mix the update with the rest of an interrupted one") {
                val scene = scene().prepareUpdate()
                scene.oldVersion.write("lib/older.jar", "older")

                scene.run() shouldBe 0

                scene.shouldHaveTheNewVersion()
            }

            test("puts the old version back when the update can't be copied") {
                val scene = scene().prepareUpdate()
                scene.bash.replaceCommand("cp", "/bin/cp \"$@\"\nexit 1")

                scene.run() shouldBe 5

                scene.shouldHaveTheOldVersion()
                scene.update.resolve("${system.libraries}/new.jar").readText() shouldBe "new"
            }

            test("keeps the installed app when the update is empty") {
                val scene = scene()
                scene.update.mkdirs()

                scene.run() shouldBe 3

                // it was not stopped, so it is not started
                scene.startedVersion shouldBe null
                scene.installation.resolve("${system.libraries}/old.jar").readText() shouldBe "old"
            }

            test("stops all the processes of the app") {
                val scene = scene().prepareUpdate()
                val app = ProcessBuilder(TestBash.path, "-c", "sleep 600 & echo $!; sleep 600 & echo $!; wait").start()
                val processes = app.inputStream.bufferedReader().run { listOf(readLine(), readLine()) }.joinToString(" ")
                try {
                    scene.bash.replaceCommand(
                        system.findsProcesses,
                        """
                        case "$*" in *$appName) ;; *) exit 1 ;; esac
                        for pid in $processes; do if kill -0 ${'$'}pid 2>/dev/null; then printf '%s ' ${'$'}pid; fi; done
                        """.trimIndent()
                    )

                    scene.run() shouldBe 0

                    app.waitFor(30, TimeUnit.SECONDS) shouldBe true
                    scene.shouldHaveTheNewVersion()
                } finally {
                    ProcessBuilder(TestBash.path, "-c", "kill -9 $processes").start().waitFor()
                }
            }

            test("does not replace an app that can't be stopped") {
                val scene = scene().prepareUpdate()
                scene.bash.replaceCommand(system.findsProcesses, "echo 4242")
                scene.bash.replaceCommand("sleep", "exit 0")
                scene.bash.runFirst("kill() { return 0; }")

                scene.run() shouldBe 1

                scene.shouldHaveTheOldVersion()
            }

            test("does not wait for the app of another user") {
                val scene = scene().prepareUpdate()
                scene.bash.replaceCommand(system.findsProcesses, "echo 4242")
                scene.bash.replaceCommand("sleep", "exit 0")
                // what bash answers for a process of somebody else
                scene.bash.runFirst("kill() { return 1; }")

                scene.run() shouldBe 0

                scene.shouldHaveTheNewVersion()
            }
        }
    }

    test("puts everything back when only a part of the old version can be moved").config(enabled = TestBash.path != null) {
        val scene = Scene(UnixSystem.Linux, tempdir(), tempdir()).prepareUpdate()
        // the second folder is refused
        scene.bash.replaceCommand(
            "mv",
            """
            echo moved >> "$0.calls"
            if [ "$(grep -c moved "$0.calls")" = 2 ]; then exit 1; fi
            exec /bin/mv "$@"
            """.trimIndent()
        )

        scene.run() shouldBe 5

        scene.shouldHaveTheOldVersion()
    }
})

private fun File.write(path: String, content: String): File {
    return resolve(path).apply {
        parentFile.mkdirs()
        writeText(content)
    }
}
