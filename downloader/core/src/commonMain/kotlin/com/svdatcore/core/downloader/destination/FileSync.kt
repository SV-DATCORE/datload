package com.svdatcore.core.downloader.destination

import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

/**
 * Waits until the content of a file which is not used anymore is really on the disk.
 *
 * Another program, for example an antivirus, may keep the file for itself: the system then writes it a bit later.
 * @throws IOException when the disk refuses the content
 */
internal fun File.syncToDisk() {
    if (!exists()) return
    val channel = try {
        FileChannel.open(toPath(), StandardOpenOption.WRITE)
    } catch (e: IOException) {
        println("WARNING: $this is not saved yet, ${e::class.simpleName}")
        return
    }
    channel.use { it.force(false) }
}
