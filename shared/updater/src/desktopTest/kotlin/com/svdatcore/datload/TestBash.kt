package com.svdatcore.datload

import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Runs the real scripts with the bash of this computer. The commands that would touch the computer, or that it does not
 * have, are replaced.
 */
internal class TestBash(folder: File) {
    private val commands = folder.resolve("commands").apply { mkdirs() }
    private val firstLines = folder.resolve("first-lines.sh").apply {
        // on Windows, bash puts its own commands before the ones of the PATH that it receives
        writeText("unset BASH_ENV\nPATH=\"$(cd '${commands.invariantSeparatorsPath}' && pwd):\$PATH\"\n")
    }

    /** the command can find its own files next to `$0` */
    fun replaceCommand(name: String, script: String) {
        commands.resolve(name).apply { writeText("#!/bin/sh\n$script\n") }.setExecutable(true)
    }

    /** for what bash does itself, like `kill` */
    fun runFirst(line: String) = firstLines.appendText("$line\n")

    fun run(process: ProcessBuilder): Int {
        process.command()[0] = checkNotNull(path)
        // bash runs this file before a script
        process.environment()["BASH_ENV"] = firstLines.invariantSeparatorsPath
        val running = process.start()
        running.outputStream.close()
        check(running.waitFor(60, TimeUnit.SECONDS)) {
            running.destroyForcibly()
            "the script doesn't end"
        }
        return running.exitValue()
    }

    companion object {
        /** null when this computer has no bash. The one in the folder of Windows starts another system. */
        val path: String? by lazy {
            if (Platform.isWindows()) {
                inPath("git.exe")
                    .flatMap { git -> generateSequence(git.parentFile) { it.parentFile } }
                    .map { it.resolve("bin/bash.exe") }
                    .firstOrNull { it.isFile }?.path
            } else {
                inPath("bash").firstOrNull()?.path
            }
        }

        private fun inPath(program: String): Sequence<File> {
            return System.getenv("PATH").orEmpty().splitToSequence(File.pathSeparator)
                .map { File(it, program) }
                .filter { it.isFile }
        }
    }
}
