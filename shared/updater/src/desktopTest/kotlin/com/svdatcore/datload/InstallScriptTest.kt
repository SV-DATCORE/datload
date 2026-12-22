package com.svdatcore.datload

import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isMac
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File
import java.security.MessageDigest

/**
 * Runs scripts/install.sh with a home folder and a GitHub of its own.
 */
class InstallScriptTest : FunSpec({
    class Scene(root: File, commands: File) {
        val bash = TestBash(commands)
        val home = root.resolve("Tom & Léa")
        val app = home.resolve(".local/Datload")
        val temporaryFolder = root.resolve("temporary").apply { mkdirs() }
        private val system = root.resolve("os-release")
        private val script = root.resolve("install.sh")
        private val output = root.resolve("output.txt")
        private val answers = root.resolve("answers").apply { mkdirs() }

        val messages get() = output.readText()
        val downloads get() = answers.resolve("downloads.txt").takeIf { it.exists() }?.readText().orEmpty()

        init {
            home.mkdirs()
            useSystem("Ubuntu")
            script.writeText(File("../../scripts/install.sh").readText().replace("/etc/os-release", "\"\$OS_RELEASE\""))
            bash.replaceCommand("uname", "echo x86_64")
            bash.replaceCommand("pidof", "exit 1")
            // the address is the last argument, the file is after "-o"
            bash.replaceCommand(
                "curl",
                """
                file=
                while [ $# -gt 1 ]; do if [ "$1" = -o ]; then file="$2"; fi; shift; done
                echo "$1" >> "${'$'}ANSWERS/downloads.txt"
                case "$1" in
                    https://api.github.com/*) cat "${'$'}ANSWERS/release.json" ;;
                    *) cat "${'$'}ANSWERS/archive" > "${'$'}file" ;;
                esac
                """.trimIndent()
            )
            // tar reads "C:" as the name of another computer, and Windows gives such a path to mktemp
            bash.runFirst("export TMPDIR=\"$(cd '${temporaryFolder.invariantSeparatorsPath}' && pwd)\"")
        }

        fun useSystem(name: String) = system.writeText("NAME=\"$name\"\n")

        fun installOldVersion() = apply {
            app.resolve("bin/Datload").write("old")
            app.resolve("bin/DatloadCli").write("#!/bin/sh\necho DatloadCli version 1.0.0\n").setExecutable(true)
            app.resolve("lib/old.jar").write("old")
            app.resolve(".datload/settings.json").write("mine")
        }

        fun publish(hash: (ByteArray) -> String? = ::sha256) = apply {
            val files = answers.resolve("files/Datload")
            files.resolve("bin/Datload").write("new")
            files.resolve("lib/new.jar").write("new")
            ProcessBuilder(TestBash.path, "-c", "tar -czf ../archive Datload")
                .directory(files.parentFile).start().waitFor() shouldBe 0
            val digest = hash(answers.resolve("archive").readBytes())?.let { "\"sha256:$it\"" }
            fun asset(name: String, digest: String?) = """
                {
                  "name": "$name",
                  "uploader": { "login": "somebody" },
                  "digest": $digest,
                  "download_count": 3
                }
            """
            answers.resolve("release.json").writeText(
                """
                {
                  "tag_name": "v1.2.0",
                  "name": "1.2.0",
                  "assets": [
                    ${asset("Datload_1.2.0_linux_arm64.tar.gz", "\"sha256:${"a".repeat(64)}\"")},
                    ${asset("Datload_1.2.0_linux_x64.tar.gz", digest)},
                    ${asset("Datload_1.2.0_linux_x64.tar.gz.md5", "\"sha256:${"b".repeat(64)}\"")}
                  ]
                }
                """.trimIndent()
            )
        }

        fun loseTheArchive() = answers.resolve("archive").delete()

        fun run(): Int {
            val process = ProcessBuilder("bash", script.path).redirectErrorStream(true).redirectOutput(output)
            process.environment().apply {
                remove("XDG_CACHE_HOME")
                put("HOME", home.path)
                put("ANSWERS", answers.invariantSeparatorsPath)
                put("OS_RELEASE", system.invariantSeparatorsPath)
            }
            return bash.run(process)
        }

        fun shouldHaveTheNewVersion() {
            app.resolve("bin/Datload").readText() shouldBe "new"
            app.resolve("lib").list().orEmpty().toList() shouldBe listOf("new.jar")
            home.resolve(".local/bin/Datload").exists() shouldBe true
            home.resolve(".local/share/applications/com.svdatcore.datload.desktop").readText() shouldContain "Exec="
            temporaryFolder.list().orEmpty().toList() shouldBe emptyList()
        }

        fun shouldHaveTheOldVersion() {
            app.resolve("bin/Datload").readText() shouldBe "old"
            app.resolve("lib").list().orEmpty().toList() shouldBe listOf("old.jar")
            temporaryFolder.list().orEmpty().toList() shouldBe emptyList()
        }

        private fun File.write(content: String): File {
            parentFile.mkdirs()
            writeText(content)
            return this
        }
    }

    context("install.sh").config(enabled = TestBash.path != null && !Platform.isMac()) {
        fun scene() = Scene(tempdir(), tempdir())

        test("installs the app") {
            val scene = scene().publish()

            scene.run() shouldBe 0

            scene.shouldHaveTheNewVersion()
            scene.home.resolve(".cache/datload-installer.log").readText() shouldContain "installed successfully"
        }

        test("replaces the files of the installed version, and keeps the ones of the user") {
            val scene = scene().publish().installOldVersion()

            scene.run() shouldBe 0

            scene.shouldHaveTheNewVersion()
            scene.app.resolve(".datload/settings.json").readText() shouldBe "mine"
        }

        test("downloads nothing when the latest version is installed") {
            val scene = scene().publish().installOldVersion()
            scene.app.resolve("bin/DatloadCli").writeText("#!/bin/sh\necho DatloadCli version 1.2.0\n")

            scene.run() shouldBe 0

            scene.shouldHaveTheOldVersion()
            scene.downloads shouldNotContain "tar.gz"
        }

        test("keeps the installed version when the download fails") {
            val scene = scene().publish().installOldVersion()
            scene.loseTheArchive()

            scene.run() shouldBe 1

            scene.shouldHaveTheOldVersion()
        }

        listOf("another" to "c".repeat(64), "no" to null).forEach { (name, hash) ->
            test("keeps the installed version when the file has $name hash") {
                val scene = scene().publish { hash }.installOldVersion()

                scene.run() shouldBe 1

                scene.shouldHaveTheOldVersion()
            }
        }

        test("installs on a system that has another package manager") {
            val scene = scene().publish()
            scene.useSystem("Arch Linux")

            scene.run() shouldBe 0

            scene.shouldHaveTheNewVersion()
        }

        test("asks for curl before it needs it") {
            val scene = scene().publish()
            scene.useSystem("Arch Linux")
            scene.bash.runFirst("command() { [ \"$2\" != curl ] && builtin command \"$@\"; }")

            scene.run() shouldBe 1

            scene.messages shouldContain "install curl with the package manager"
            scene.downloads shouldBe ""
        }
    }
})

private fun sha256(content: ByteArray): String {
    return MessageDigest.getInstance("SHA-256").digest(content).toHexString()
}
