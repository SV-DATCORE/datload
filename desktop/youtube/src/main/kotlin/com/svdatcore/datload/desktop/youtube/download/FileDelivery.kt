package com.svdatcore.datload.desktop.youtube.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Brings a finished file from the work folder to the place chosen by the user.
 */
class FileDelivery(
    private val isSameDisk: (File, File) -> Boolean = ::areOnSameDisk,
    private val copy: suspend (source: File, destination: File) -> Unit = ::copyInPieces,
) {
    /**
     * On another disk this is a long copy. It is made under a temporary name, so a half copied file never looks
     * finished, and cancelling stops it. Nothing suspends after the last step: a file that arrived is never reported
     * as cancelled.
     *
     * @param canReplace whether a file that already has this name may be replaced, otherwise it is an [IOException]
     */
    suspend fun deliver(source: File, output: File, canReplace: Boolean) {
        if (isSameDisk(source, output.parentFile)) return rename(source, output, canReplace)
        val arriving = output.resolveSibling("${output.name}$ARRIVING_SUFFIX")
        try {
            copy(source, arriving)
            rename(arriving, output, canReplace)
        } finally {
            Files.deleteIfExists(arriving.toPath())
        }
    }

    private fun rename(source: File, output: File, canReplace: Boolean) {
        val options = if (canReplace) arrayOf(StandardCopyOption.REPLACE_EXISTING) else emptyArray()
        Files.move(source.toPath(), output.toPath(), *options)
    }

    companion object {
        const val ARRIVING_SUFFIX = ".datload"
    }
}

private const val PIECE_SIZE = 1 shl 20

/**
 * [Files.copy] can't be interrupted, and the file may weigh several gigabytes
 */
internal suspend fun copyInPieces(source: File, destination: File) = withContext(Dispatchers.IO) {
    source.inputStream().use { input ->
        destination.outputStream().use { output ->
            val piece = ByteArray(PIECE_SIZE)
            while (true) {
                ensureActive()
                val count = input.read(piece)
                if (count < 0) break
                output.write(piece, 0, count)
            }
        }
    }
}

internal fun areOnSameDisk(first: File, second: File): Boolean {
    return try {
        Files.getFileStore(first.toPath()) == Files.getFileStore(second.toPath())
    } catch (_: IOException) {
        false // some network drives don't tell, copying always works
    }
}
