package com.svdatcore.datload.desktop.release

import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

private val scripts = File("../../scripts/windows").canonicalFile
private const val TEST_SIGNER = "CN=Datload Test"
private const val TEST_PASSWORD = "datload-test"
private const val ENTRY_TIME = 1_700_000_000_000

private class Outcome(val exitCode: Int, val output: String)

private fun run(vararg command: String, environment: Map<String, String> = emptyMap()): Outcome {
    val process = ProcessBuilder(*command)
        .redirectErrorStream(true)
        .apply { environment().putAll(environment) }
        .start()
    process.outputStream.close()
    val output = process.inputStream.bufferedReader().readText()
    check(process.waitFor(60, TimeUnit.SECONDS)) { "the command doesn't end" }
    return Outcome(process.exitValue(), output)
}

// the paths go through the environment: nothing to escape
private fun powershell(script: String, environment: Map<String, String> = emptyMap()) = run(
    "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command",
    "[Console]::OutputEncoding = [Text.Encoding]::UTF8; \$ErrorActionPreference = 'Stop'; . \"\$env:SIGNING\"; $script",
    environment = environment + ("SIGNING" to scripts.resolve("signing.ps1").path),
)

private fun File.signer() = powershell(
    "(Get-AuthenticodeSignature -LiteralPath \$env:FILE).SignerCertificate.Subject", mapOf("FILE" to path),
).output.trim()

private fun File.writeZip(entries: Map<String, ByteArray>) = apply {
    ZipOutputStream(outputStream()).use { zip ->
        entries.forEach { (name, content) ->
            zip.putNextEntry(ZipEntry(name).apply { time = ENTRY_TIME })
            zip.write(content)
        }
    }
}

private fun File.readZip() = ZipFile(this).use { zip ->
    zip.entries().asSequence().associate { it.name to zip.getInputStream(it).readBytes() }
}

class WindowsSigningTest : FunSpec({
    test("PowerShell 5 only reads the accents of the scripts when they start with a byte order mark") {
        scripts.listFiles { file -> file.extension == "ps1" }.orEmpty().toList().also { it.size shouldNotBe 0 }.forEach {
            withClue(it.name) { it.readBytes().take(3) shouldBe listOf(0xEF, 0xBB, 0xBF).map(Int::toByte) }
        }
    }

    context("on Windows").config(enabled = Platform.isWindows()) {
        val folder = tempdir()
        val certificate = folder.resolve("test.pfx")
        val signed = mapOf(
            "DATLOAD_SIGN_TEST_CERTIFICATE" to certificate.path,
            "DATLOAD_SIGN_TEST_PASSWORD" to TEST_PASSWORD,
        )
        val unsigned = folder.resolve("unsigned.exe")
        val signedByMicrosoft = File(System.getenv("SystemRoot"), "System32/cmd.exe").readBytes()

        beforeContainer {
            if (certificate.exists()) return@beforeContainer
            run(
                File(System.getProperty("java.home"), "bin/keytool.exe").path, "-genkeypair", "-alias", "test",
                "-keyalg", "RSA", "-keysize", "2048", "-validity", "2", "-dname", TEST_SIGNER,
                "-ext", "ExtendedKeyUsage=codeSigning", "-storetype", "PKCS12",
                "-keystore", certificate.path, "-storepass", TEST_PASSWORD,
            ).run { withClue(output) { exitCode shouldBe 0 } }
            powershell(
                "Add-Type -OutputType ConsoleApplication -OutputAssembly \$env:FILE " +
                        "-TypeDefinition 'class App { static void Main() {} }'",
                mapOf("FILE" to unsigned.path),
            ).run { withClue(output) { exitCode shouldBe 0 } }
        }

        context("the archive of the app") {
            val jar = folder.resolve("native.jar").writeZip(
                mapOf("lib/engine.dll" to unsigned.readBytes(), "LICENSE" to "MIT".toByteArray())
            )
            val entries = mapOf(
                "Datload/Datload.exe" to unsigned.readBytes(),
                "Datload/app/native.jar" to jar.readBytes(),
                "Datload/app/é [1].txt" to "content".toByteArray(),
                "Datload/runtime/bin/java.exe" to signedByMicrosoft,
            )
            val archive = folder.resolve("Datload_9.9.9_windows_x64.zip").writeZip(entries)
            val outcome = powershell(
                "Protect-AppArchive -Archive \$env:ARCHIVE -Folder \$env:FOLDER",
                signed + mapOf("ARCHIVE" to archive.path, "FOLDER" to folder.resolve("app image").path),
            )
            withClue(outcome.output) { outcome.exitCode shouldBe 0 }
            val result = archive.readZip()

            test("has its programs signed, also in the jar files") {
                val program = folder.resolve("result.exe").apply { writeBytes(result.getValue("Datload/Datload.exe")) }
                program.signer() shouldBe TEST_SIGNER
                val resultJar = folder.resolve("result.jar")
                    .apply { writeBytes(result.getValue("Datload/app/native.jar")) }.readZip()
                folder.resolve("result.dll").apply { writeBytes(resultJar.getValue("lib/engine.dll")) }
                    .signer() shouldBe TEST_SIGNER
                resultJar.getValue("LICENSE").decodeToString() shouldBe "MIT"
            }

            test("gives the same signed files to the installer") {
                folder.resolve("app image/Datload/Datload.exe").readBytes() shouldBe
                        result.getValue("Datload/Datload.exe")
                folder.resolve("app image/Datload/app/native.jar").readBytes() shouldBe
                        result.getValue("Datload/app/native.jar")
            }

            test("keeps everything else as it is") {
                result.keys.toList() shouldBe entries.keys.toList()
                result.getValue("Datload/runtime/bin/java.exe") shouldBe signedByMicrosoft
                result.getValue("Datload/app/é [1].txt").decodeToString() shouldBe "content"
                ZipFile(archive).use { zip -> zip.entries().asSequence().map { it.time }.toSet() } shouldBe
                        setOf(ENTRY_TIME)
            }
        }

        test("a program changed after its signature is refused") {
            val program = folder.resolve("changed/Datload.exe").apply { parentFile.mkdirs() }
            unsigned.copyTo(program)
            powershell("Protect-Program -Files \$env:FILE", signed + ("FILE" to program.path)).exitCode shouldBe 0
            // in the text "This program cannot be run in DOS mode", which the signature covers
            program.writeBytes(program.readBytes().also { it[0x50] = (it[0x50] + 1).toByte() })

            val outcome = powershell(
                "Get-UnsignedProgram -Folder \$env:FOLDER", mapOf("FOLDER" to program.parentFile.path),
            )
            outcome.exitCode shouldNotBe 0
            outcome.output shouldContain "Datload.exe"
        }

        test("without the certificate, says what to open") {
            val outcome = powershell("Find-PublisherCertificate -Publisher 'Nobody has this name'")
            outcome.exitCode shouldNotBe 0
            outcome.output shouldContain "SimplySign Desktop"
        }

        test("files signed with a test certificate are never sent") {
            val outcome = run(
                "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                "-File", scripts.resolve("sign-release.ps1").path,
                "-Version", "9.9.9", "-TestCertificate", certificate.path, "-Upload",
            )
            outcome.exitCode shouldNotBe 0
            outcome.output shouldContain "certificat de test"
        }
    }
})
