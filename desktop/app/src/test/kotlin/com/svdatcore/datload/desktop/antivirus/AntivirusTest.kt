package com.svdatcore.datload.desktop.antivirus

import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadItem
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import com.svdatcore.datload.desktop.storage.DownloadToolsSettings
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

/** A program of every computer which has Java: it answers 0 for `--version`, and 1 for a file it can't read. */
private val java = File(System.getProperty("java.home"), if (Platform.isWindows()) "bin/java.exe" else "bin/java")

class AntivirusCommandTest : FunSpec({
    val folder = tempdir()
    val file = folder.resolve("a file & calc.zip").apply { writeText("a") }

    test("the path of the file is a single argument") {
        val command = AntivirusCommand.parse("\"${java.path}\" /scan \"/path={file}\" /quiet")!!
        command.forFile(file) shouldBe listOf(java.path, "/scan", "/path=${file.absolutePath}", "/quiet")
        AntivirusCommand.parse("\"${java.path}\" -s")!!.forFile(file) shouldBe listOf(java.path, "-s", file.absolutePath)
    }

    test("knows what the answers of ClamAV mean") {
        AntivirusCommand(File("/usr/bin/clamscan"), listOf()).threatCode shouldBe 1
        AntivirusCommand(java, listOf()).threatCode shouldBe null
    }

    test("refuses what is not a program") {
        val script = folder.resolve("scan.cmd").apply { writeText("") }
        listOf("", "clamscan", "\"${folder.path}\"", "\"${script.path}\" {file}", "\"${folder.path}/missing.exe\"")
            .map(AntivirusCommand::parse).all { it == null } shouldBe true
    }
})

class AntivirusGuardTest : FunSpec({
    test("the computer is not shut down during a scan") {
        val sleep = tempdir().resolve("Sleep.java").apply {
            writeText("class Sleep { public static void main(String[] a) throws Exception { Thread.sleep(4000); } }")
        }
        val settings = DownloadToolsSettings(isAntivirusEnabled = true, antivirusCommand = "\"${java.path}\" \"${sleep.path}\"")
        val item = HttpDownloadItem(link = "https://a.example/a", id = 1, folder = "f", name = "a")
        coroutineScope {
            val guard = AntivirusGuard(MutableStateFlow(settings), AntivirusScanner(), this) { sleep }
            val duration = measureTime {
                guard.onDownloadCompleted(item)
                guard.awaitScans()
            }
            (duration > 4.seconds) shouldBe true
        }
    }
})

class AntivirusScannerTest : FunSpec({
    val folder = tempdir()
    val file = folder.resolve("a.zip").apply { writeText("a") }

    test("understands the answers") {
        AntivirusScanner.resultOf(0, "found no threats") shouldBe ScanResult.Clean
        val defender = "Scanning C:\\a.zip found 1 threats.\n\nThreat                  : Virus:DOS/Test_File\nResources : 1 total\n"
        AntivirusScanner.resultOf(2, defender) shouldBe ScanResult.Threat("Virus:DOS/Test_File")
        AntivirusScanner.resultOf(1, "/tmp/a.zip: Win.Test.EICAR_HDB-1 FOUND\n") shouldBe
                ScanResult.Threat("Win.Test.EICAR_HDB-1")
        AntivirusScanner.resultOf(2, "CmdTool: Failed with hr = 0x80070002. Check C:\\MpCmdRun.log") shouldBe
                ScanResult.NotScanned("0x80070002")
        AntivirusScanner.resultOf(3, "") shouldBe ScanResult.Threat(null)
        // ClamAV without its list of viruses
        AntivirusScanner.resultOf(2, "LibClamAV Error: cli_loaddbdir: No supported database files", threatCode = 1) shouldBe
                ScanResult.NotScanned("code 2")
        AntivirusScanner.resultOf(1, "", threatCode = 1) shouldBe ScanResult.Threat(null)
    }

    test("runs the program") {
        val scanner = AntivirusScanner()
        scanner.scan(AntivirusCommand(java, listOf("--version", AntivirusCommand.FILE)), file) shouldBe ScanResult.Clean
        scanner.scan(AntivirusCommand(java, listOf("-jar")), file) shouldBe ScanResult.Threat(null)
        scanner.scan(AntivirusCommand(folder.resolve("missing"), listOf()), file).shouldBeInstanceOf<ScanResult.NotScanned>()
        scanner.scan(AntivirusCommand(java, listOf("--version")), folder.resolve("gone"))
            .shouldBeInstanceOf<ScanResult.NotScanned>()
    }

    test("does not wait forever") {
        val sleep = folder.resolve("Sleep.java").apply {
            writeText("class Sleep { public static void main(String[] a) throws Exception { Thread.sleep(60000); } }")
        }
        val command = AntivirusCommand(java, listOf(sleep.path, AntivirusCommand.FILE))
        AntivirusScanner(timeout = 300.milliseconds).scan(command, file).shouldBeInstanceOf<ScanResult.NotScanned>()
    }
})
