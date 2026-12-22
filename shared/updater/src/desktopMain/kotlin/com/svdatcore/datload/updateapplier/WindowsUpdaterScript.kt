package com.svdatcore.datload.updateapplier

import java.io.File

/**
 * Prepares the process that replaces the app's files on Windows.
 *
 * cmd reads a script with the code page of the computer, and it cuts a command at the spaces and at characters like
 * `&`. So no path is written in the script or in the command: the folders are environment variables, and the script is
 * started from its own folder.
 */
internal object WindowsUpdaterScript {
    private const val SCRIPT_NAME = "datload-updater.bat"

    fun prepare(
        script: String,
        scriptFolder: File,
        updateFolder: File,
        installationFolder: File,
        logFile: File,
        afterUpdate: AfterUpdate = AfterUpdate.OpenWindow,
    ): ProcessBuilder {
        // cmd can miss a label in a script that doesn't have the line endings of Windows
        scriptFolder.resolve(SCRIPT_NAME).writeText(script.lines().joinToString("\r\n"))
        return ProcessBuilder("cmd", "/d", "/c", ".\\$SCRIPT_NAME")
            .directory(scriptFolder)
            .redirectErrorStream(true)
            .redirectOutput(logFile)
            .apply {
                environment()["DATLOAD_UPDATE_FOLDER"] = updateFolder.absolutePath
                environment()["DATLOAD_INSTALLATION_FOLDER"] = installationFolder.absolutePath
                environment()["DATLOAD_AFTER_UPDATE"] = afterUpdate.scriptOption()
            }
    }
}
