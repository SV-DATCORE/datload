package com.svdatcore.datload.updateapplier

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UpdateArchiveTest : FunSpec({
    fun zipOf(folder: File, vararg entries: Pair<String, String>): File {
        val archive = folder.resolve("update.zip")
        ZipOutputStream(archive.outputStream()).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return archive
    }

    test("extracts the files of the update") {
        val folder = tempdir()
        val destination = folder.resolve("extracted")
        extractTo(zipOf(folder, "Datload/app/Datload.cfg" to "ok"), destination)
        destination.resolve("Datload/app/Datload.cfg").readText() shouldBe "ok"
    }

    test("does not mix the update with an older one that could not be installed") {
        val folder = tempdir()
        val extracted = folder.resolve("extracted")
        extracted.resolve("Datload/app").mkdirs()
        extracted.resolve("Datload/app/older.jar").writeText("older")

        val update = UpdateInstallerFromArchiveFile(
            archiveFile = zipOf(folder, "Datload/app/Datload.cfg" to "ok"),
            installationFolder = folder.resolve("installation").path,
            folderToExtractUpdate = extracted,
            appFolderInArchive = "Datload",
            logDir = folder.path,
        ).extractUpdate()

        update.resolve("app").list().orEmpty().toList() shouldBe listOf("Datload.cfg")
    }

    test("never writes outside of the destination") {
        val folder = tempdir()
        shouldThrow<IllegalArgumentException> {
            extractTo(zipOf(folder, "../outside.txt" to "bad"), folder.resolve("extracted"))
        }
        folder.resolve("outside.txt").exists() shouldBe false
    }

    test("a folder that starts with the same name is also outside") {
        val folder = tempdir()
        shouldThrow<IllegalArgumentException> {
            extractTo(zipOf(folder, "../extracted-2/file.txt" to "bad"), folder.resolve("extracted"))
        }
        folder.resolve("extracted-2").exists() shouldBe false
    }

    test("a broken tar.gz is an error") {
        val folder = tempdir()
        val archive = folder.resolve("update.tar.gz").apply { writeText("not an archive") }
        shouldThrow<IllegalStateException> { extractTo(archive, folder.resolve("extracted")) }
    }
})
