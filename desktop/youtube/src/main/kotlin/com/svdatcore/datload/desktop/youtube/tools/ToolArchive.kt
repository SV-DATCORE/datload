package com.svdatcore.datload.desktop.youtube.tools

import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

internal object ToolArchive {
    private const val MAX_UNPACKED_BYTES = 1L shl 30
    private val plainName = Regex("[A-Za-z0-9._+-]+")
    private val licenseName = Regex("(?i)(license|copying)(\\.(txt|md))?")

    /**
     * Copies the files of one folder, without its subfolders, plus the licenses.
     * Names are rebuilt from their last part only, so an entry can't choose where it is written.
     */
    fun extract(archive: File, folder: String, destination: File) {
        var unpacked = 0L
        ZipFile(archive).use { zip ->
            zip.entries().asSequence()
                .filter { !it.isDirectory && isWanted(it, folder) }
                .forEach { entry ->
                    val file = destination.resolve(entry.name.substringAfterLast('/'))
                    zip.getInputStream(entry).use { input ->
                        file.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                unpacked += count
                                if (unpacked > MAX_UNPACKED_BYTES) throw IOException("The archive is too big")
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                }
        }
    }

    private fun isWanted(entry: ZipEntry, folder: String): Boolean {
        val parts = entry.name.split('/')
        if (parts.any { it == ".." }) return false
        val name = parts.last()
        if (!plainName.matches(name) || name.all { it == '.' }) return false
        val parent = parts.dropLast(1).lastOrNull().orEmpty()
        return parent == folder || licenseName.matches(name)
    }
}
