package com.svdatcore.datload.desktop.utils

import com.svdatcore.core.util.logger.appLogger
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.attribute.UserDefinedFileAttributeView

/**
 * Tells Windows that a file comes from the Internet, like the browsers do: it then checks a program before its first
 * start, and Office opens a document in its protected view.
 *
 * The address of the file is not written: it may contain a private key, and the mark stays with the file.
 */
object InternetFileMark {
    /** Windows reads it in this stream of the file, which Java shows as an attribute */
    const val NAME = "Zone.Identifier"
    const val CONTENT = "[ZoneTransfer]\r\nZoneId=3\r\n"

    fun putOn(file: File) {
        if (!Platform.isWindows() || !file.isFile) return
        // writing the mark changes this date, which may be the one given by the server
        val lastModified = file.lastModified()
        // the file itself is complete: whatever happens here, the download is finished
        runCatching {
            val path = file.toPath()
            // the disks in FAT32 or exFAT, like most USB keys, have no place for it
            if (!Files.getFileStore(path).supportsFileAttributeView(UserDefinedFileAttributeView::class.java)) return
            Files.getFileAttributeView(path, UserDefinedFileAttributeView::class.java)
                .write(NAME, ByteBuffer.wrap(CONTENT.encodeToByteArray()))
            file.setLastModified(lastModified)
        }.onFailure { appLogger.e(it) { "can't mark a file as coming from the Internet" } }
    }
}
