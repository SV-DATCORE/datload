package com.svdatcore.datload.updateapplier

import java.io.File

/**
 * Prepares the process that replaces the app's files on Linux and macOS.
 *
 * The folders are arguments of the script, they are never written in a command: bash would read again the `$`, the
 * quotes and the backticks that a path can contain.
 */
internal object BashUpdaterScript {
    private const val SCRIPT_NAME = "datload-updater.sh"

    fun prepare(
        script: String,
        scriptFolder: File,
        updateFolder: File,
        installationFolder: File,
        logFile: File,
        afterUpdate: AfterUpdate = AfterUpdate.OpenWindow,
    ): ProcessBuilder {
        val scriptFile = scriptFolder.resolve(SCRIPT_NAME)
        scriptFile.writeText(script)
        return ProcessBuilder(
            "bash", scriptFile.path, updateFolder.path, installationFolder.path, afterUpdate.scriptOption()
        )
            .redirectErrorStream(true)
            .redirectOutput(logFile)
    }
}
