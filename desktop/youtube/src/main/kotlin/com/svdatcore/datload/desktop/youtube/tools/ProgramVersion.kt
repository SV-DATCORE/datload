package com.svdatcore.datload.desktop.youtube.tools

import com.svdatcore.datload.desktop.youtube.ytdlp.folderOf
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val VERSION_TIMEOUT_SECONDS = 10L

/**
 * the first line printed by `program --version`
 */
internal fun readProgramVersion(program: File): String? {
    val output = File.createTempFile("datload-version", ".txt")
    return try {
        val process = ProcessBuilder(program.absolutePath, "--version")
            .directory(folderOf(program))
            .redirectErrorStream(true)
            .redirectOutput(output)
            .start()
        process.outputStream.close()
        if (process.waitFor(VERSION_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            output.useLines { it.firstOrNull() }
        } else {
            process.destroyForcibly()
            null
        }
    } catch (_: IOException) {
        null // a program that can't start is the same as no program
    } finally {
        output.delete()
    }
}
