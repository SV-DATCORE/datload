package com.svdatcore.datload.updateapplier

import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.withoutJPackageEnvVariable
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer
import okio.use
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * the duty of the script is
 * it accepts [folderToExtractUpdate], [installationFolder]
 * 1. stop the app
 * 2. remove the installed app files
 * 3. copy [folderToExtractUpdate] into [installationFolder]
 * 4. remove [folderToExtractUpdate]
 * 5. start the app again
 */
class UpdateInstallerFromArchiveFile(
    private val archiveFile: File,
    private val installationFolder: String,
    private val folderToExtractUpdate: File,
    private val appFolderInArchive: String,
    private val logDir: String,
) : UpdateInstaller {
    // only this user can write in it, a fixed name in the shared temporary folder could be prepared by somebody else
    private val scriptFolder by lazy {
        Files.createTempDirectory("datload-updater").toFile()
    }

    private fun getScriptPath(logFile: String): String {
        val platform = Platform.getCurrentPlatform()
        val updaterPath = "com/svdatcore/datload/updater"
        val scriptForPlatform = when (platform) {
            Platform.Desktop.Linux -> "$updaterPath/updater_linux.sh"
            Platform.Desktop.MacOS -> "$updaterPath/updater_macos.sh"
            Platform.Desktop.Windows -> "$updaterPath/updater_windows.bat"

            else -> error("script for this platform not found")
        }.toPath()
        extractTo(archiveFile, folderToExtractUpdate)
        val updateFolder = folderToExtractUpdate.resolve(appFolderInArchive)
        require(updateFolder.exists()) {
            "Can't find required files for this update please update it manually"
        }
        val scriptExtension = scriptForPlatform.toString().substringAfterLast('.', "")
        val scriptContent = FileSystem.RESOURCES.source(scriptForPlatform).buffer().use {
            it.readUtf8()
        }
        val scriptPathInTempFolder = scriptFolder.resolve("datload-updater.$scriptExtension")
        scriptPathInTempFolder.writeText(scriptContent)
        val scriptContentFile = scriptPathInTempFolder.path
        val commandToRun = when (platform) {
            Platform.Desktop.Linux -> execInBash(
                scriptPath = scriptContentFile,
                updateFolder = updateFolder.path,
                installationFolder = installationFolder,
                logFile = logFile,
            )

            Platform.Desktop.MacOS -> execInBash(
                scriptPath = scriptContentFile,
                updateFolder = updateFolder.path,
                installationFolder = installationFolder,
                logFile = logFile,
            )

            Platform.Desktop.Windows -> execInCMD(
                scriptPath = scriptContentFile,
                updateFolder = updateFolder.path,
                installationFolder = installationFolder,
                logFile = logFile,
            )

            else -> error("platform $platform not supported")
        }
        val scriptToRun = scriptFolder.resolve("datload-updater.run.$scriptExtension")
        scriptToRun.writeText(commandToRun)
        return scriptToRun.path
    }

    private fun executeScript() {
        val logFile = File(logDir, "update_log.txt")
            .apply {
                parentFile.mkdirs()
            }.path
        val scriptPath = getScriptPath(logFile)


        val command = when (val p = Platform.getCurrentPlatform()) {
            Platform.Desktop.Linux -> arrayOf("bash", scriptPath)
            Platform.Desktop.MacOS -> arrayOf("bash", scriptPath)
            Platform.Desktop.Windows -> arrayOf("cmd", "/c", scriptPath)
            else -> error("platform: $p not supported for updating by script")
        }
//        println("execute script $command")
        ProcessBuilder()
            .command(*command)
            .withoutJPackageEnvVariable()
            .start()
    }

    private fun execInCMD(
        scriptPath: String,
        updateFolder: String,
        installationFolder: String,
        logFile: String,
    ): String {
        return """
            cmd /c ""$scriptPath" "$updateFolder" "$installationFolder" > "$logFile" 2>&1"
        """.trimIndent()
    }

    private fun execInBash(
        scriptPath: String,
        updateFolder: String,
        installationFolder: String,
        logFile: String,
    ): String {
        return """
            bash "$scriptPath" "$updateFolder" "$installationFolder" > "$logFile" 2>&1 &
        """.trimIndent()
    }

    override fun installUpdate() {
        executeScript()
    }
}

internal fun extractTo(archiveFile: File, destinationFolder: File) {
    val name = archiveFile.name
    require(!destinationFolder.isFile) {
        "destination folder is a file!"
    }
    destinationFolder.mkdirs()
    require(destinationFolder.isDirectory) {
        "destination folder is not created!"
    }
    when {
        name.endsWith(".zip") -> extractZip(archiveFile, destinationFolder)
        name.endsWith("tar.gz") -> extractTarGzUsingTar(archiveFile, destinationFolder)
        else -> error("archive file not detected for this file name: $name")
    }
}

private fun extractZip(zipFile: File, outputDirPath: File) {
    ZipInputStream(zipFile.inputStream()).use { zis ->
        var entry: ZipEntry? = null
        while (true) {
            entry = zis.nextEntry
            if (entry == null) break
            val outputFile = outputDirPath.resolve(entry.name)
            require(outputFile.canonicalFile.startsWith(outputDirPath.canonicalFile)) {
                "the update contains a file that does not belong to it: ${entry.name}"
            }
            if (entry.isDirectory) {
                outputFile.mkdirs()
            } else {
                outputFile.parentFile.mkdirs()
                outputFile.outputStream().use { fileOutputStream ->
                    zis.copyTo(fileOutputStream)
                }
            }
        }
    }
}

private fun extractTarGzUsingTar(tarGzFilePath: File, outputDirPath: File) {
    val tarCommand = listOf("tar", "-xzvf", tarGzFilePath.path, "-C", outputDirPath.path)
    val process = ProcessBuilder(tarCommand)
        // nobody reads the output: without this, tar stops when the pipe is full
        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
        .redirectError(ProcessBuilder.Redirect.DISCARD)
        .start()
    val exitCode = process.waitFor()
    check(exitCode == 0) { "can't extract the update, tar exit code: $exitCode" }
}
