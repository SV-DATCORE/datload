package com.svdatcore.datload.desktop.browserextension

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private fun zipOf(files: Map<String, String>): ByteArray {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { zip ->
        files.forEach { (name, content) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray())
            zip.closeEntry()
        }
    }
    return bytes.toByteArray()
}

private fun File.relativeFiles() = walk().filter { it.isFile }.map { it.relativeTo(this).invariantSeparatorsPath }.toList()

class BrowserExtensionFilesTest : FunSpec({
    val firstVersion = mapOf(
        "build-id.txt" to "one", "manifest.json" to "{\"version\":\"1\"}", "assets/code-1.js" to "1", "serviceWorker.js" to "a",
    )
    val secondVersion = mapOf(
        "build-id.txt" to "two", "manifest.json" to "{\"version\":\"2\"}", "assets/code-2.js" to "2", "serviceWorker.js" to "b",
    )

    fun filesOf(directory: File, content: Map<String, String>) =
        BrowserExtensionFiles(directory) { zipOf(content).inputStream() }

    test("the first start creates the folder that the browser needs") {
        val directory = tempdir().resolve("extension")
        filesOf(directory, firstVersion).update() shouldBe BrowserExtensionUpdate.Installed
        directory.relativeFiles() shouldContainExactlyInAnyOrder firstVersion.keys
        directory.resolve("assets/code-1.js").readText() shouldBe "1"
    }

    test("nothing is written again for the same version") {
        val directory = tempdir().resolve("extension")
        filesOf(directory, firstVersion).update()
        val manifest = directory.resolve("manifest.json")
        manifest.setLastModified(1_000_000)
        filesOf(directory, firstVersion).update() shouldBe BrowserExtensionUpdate.AlreadyUpToDate
        manifest.lastModified() shouldBe 1_000_000
    }

    test("a new version replaces the old one") {
        val directory = tempdir().resolve("extension")
        filesOf(directory, firstVersion).update()
        filesOf(directory, secondVersion).update() shouldBe BrowserExtensionUpdate.Updated
        secondVersion.forEach { (name, content) -> directory.resolve(name).readText() shouldBe content }
    }

    test("old files stay until the next start: pages may still load them before the browser reloads the extension") {
        val directory = tempdir().resolve("extension")
        filesOf(directory, firstVersion).update()
        filesOf(directory, secondVersion).update()
        directory.resolve("assets/code-1.js").exists() shouldBe true
        filesOf(directory, secondVersion).update()
        directory.relativeFiles() shouldContainExactlyInAnyOrder secondVersion.keys
    }

    test("a damaged folder is repaired") {
        val directory = tempdir().resolve("extension")
        filesOf(directory, firstVersion).update()
        directory.resolve("serviceWorker.js").delete()
        filesOf(directory, firstVersion).update() shouldBe BrowserExtensionUpdate.Updated
        directory.resolve("serviceWorker.js").readText() shouldBe "a"
    }

    test("the id of the version is written last: the browser reloads when it sees it") {
        val names = listOf("build-id.txt", "manifest.json", "serviceWorker.js", "assets/b.js", "src/page.html", "assets/a.js")
        names.sortedInWritingOrder() shouldBe
                listOf("assets/a.js", "assets/b.js", "serviceWorker.js", "src/page.html", "manifest.json", "build-id.txt")
    }

    test("a file that is busy for a moment does not stop the update") {
        val directory = tempdir().resolve("extension")
        var failures = 2
        val files = BrowserExtensionFiles(
            directory,
            replaceFile = { from, to ->
                if (to.fileName.toString() == "serviceWorker.js" && failures-- > 0) throw AccessDeniedException(to.toFile())
                Files.move(from, to, StandardCopyOption.REPLACE_EXISTING)
            },
        ) { zipOf(firstVersion).inputStream() }
        files.update() shouldBe BrowserExtensionUpdate.Installed
        directory.relativeFiles() shouldContainExactlyInAnyOrder firstVersion.keys
    }

    test("a file that stays busy is reported, and the id of the version is not written") {
        val directory = tempdir().resolve("extension")
        val files = BrowserExtensionFiles(
            directory,
            replaceFile = { from, to ->
                if (to.fileName.toString() == "manifest.json") throw AccessDeniedException(to.toFile())
                Files.move(from, to, StandardCopyOption.REPLACE_EXISTING)
            },
        ) { zipOf(firstVersion).inputStream() }
        shouldThrow<IOException> { files.update() }
        directory.resolve("build-id.txt").exists() shouldBe false
    }

    test("an app without the extension changes nothing") {
        val directory = tempdir().resolve("extension")
        BrowserExtensionFiles(directory) { null }.update() shouldBe BrowserExtensionUpdate.NotPackaged
        directory.exists() shouldBe false
    }

    test("a package without its id is refused") {
        val directory = tempdir().resolve("extension")
        shouldThrow<IOException> { filesOf(directory, firstVersion - "build-id.txt").update() }
        directory.exists() shouldBe false
    }

    test("a package cannot write out of its folder") {
        val parent = tempdir()
        shouldThrow<IOException> {
            filesOf(parent.resolve("extension"), firstVersion + ("../outside.txt" to "x")).update()
        }
        parent.resolve("outside.txt").exists() shouldBe false
    }

    test("the app contains the real extension") {
        val directory = tempdir().resolve("extension")
        BrowserExtensionFiles.packagedWithTheApp(directory).update() shouldBe BrowserExtensionUpdate.Installed
        directory.resolve("manifest.json").readText().contains("\"key\"") shouldBe true
    }
})
