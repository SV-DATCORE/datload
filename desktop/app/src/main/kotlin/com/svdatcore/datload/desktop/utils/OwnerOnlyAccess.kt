package com.svdatcore.datload.desktop.utils

import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.createFile
import kotlin.io.path.deleteIfExists
import kotlin.io.path.isDirectory
import kotlin.io.path.setPosixFilePermissions
import kotlin.io.path.writeText

// Windows has none, and there the folder of a user is already closed to the other accounts
private val Path.hasPosixPermissions get() = "posix" in fileSystem.supportedFileAttributeViews()

/** Writes a new file that the other accounts of the computer can never read, not even while it is written. */
internal fun Path.writeOwnerOnlyText(text: String) {
    // an existing file would keep its permissions
    deleteIfExists()
    if (hasPosixPermissions) {
        createFile(PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
    } else {
        createFile()
    }
    writeText(text)
}

/** A link is left alone: the folder it leads to was chosen by the user. */
internal fun Path.closeToOtherAccounts() {
    if (!hasPosixPermissions || !isDirectory(LinkOption.NOFOLLOW_LINKS)) return
    setPosixFilePermissions(PosixFilePermissions.fromString("rwx------"))
}
