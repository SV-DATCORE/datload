package com.svdatcore.datload.desktop.utils

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import java.net.URI
import java.nio.file.FileSystem
import java.nio.file.FileSystems
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.createDirectories
import kotlin.io.path.getPosixFilePermissions
import kotlin.io.path.readText
import kotlin.io.path.setPosixFilePermissions
import kotlin.io.path.writeText

class OwnerOnlyAccessTest : FunSpec({
    // the inside of a zip file can have the permissions of Linux and macOS on every system, Windows included
    lateinit var disk: FileSystem

    beforeTest {
        val zip = tempdir().resolve("disk.zip").toURI()
        disk = FileSystems.newFileSystem(
            URI.create("jar:$zip"),
            mapOf("create" to "true", "enablePosixFileAttributes" to "true"),
        )
    }
    afterTest { disk.close() }

    test("only the owner can read the file, even when it replaces one that was open to everybody") {
        val file = disk.getPath("/app.secret")
        file.writeText("old")
        file.setPosixFilePermissions(PosixFilePermissions.fromString("rw-r--r--"))

        file.writeOwnerOnlyText("new")

        file.readText() shouldBe "new"
        PosixFilePermissions.toString(file.getPosixFilePermissions()) shouldBe "rw-------"
    }

    test("only the owner can enter the folder") {
        val folder = disk.getPath("/data").createDirectories()
        folder.setPosixFilePermissions(PosixFilePermissions.fromString("rwxr-xr-x"))

        folder.closeToOtherAccounts()

        PosixFilePermissions.toString(folder.getPosixFilePermissions()) shouldBe "rwx------"
    }

    test("a disk without these permissions is accepted") {
        val folder = tempdir().toPath()
        folder.closeToOtherAccounts()
        folder.resolve("missing").closeToOtherAccounts()
        folder.resolve("app.secret").apply {
            writeOwnerOnlyText("first")
            writeOwnerOnlyText("second")
            readText() shouldBe "second"
        }
    }
})
