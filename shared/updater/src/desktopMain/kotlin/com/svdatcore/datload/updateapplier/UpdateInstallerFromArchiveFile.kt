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

    private fun extractUpdate(): File {
        extractTo(archiveFile, folderToExtractUpdate)
        val updateFolder = folderToExtractUpdate.resolve(appFolderInArchive)
        require(updateFolder.exists()) {
            "Can't find required files for this update please update it manually"
        }
        return updateFolder
    }

    private fun readScript(name: String): String {
        val script = "com/svdatcore/datload/updater/$name".toPath()
        return FileSystem.RESOURCES.source(script).buffer().use {
            it.readUtf8()
        }
    }

    private fun windowsProcess(updateFolder: File, logFile: File): ProcessBuilder {
        return WindowsUpdaterScript.prepare(
            script = readScript("updater_windows.bat"),
            scriptFolder = scriptFolder,
            updateFolder = updateFolder,
            installationFolder = File(installationFolder),
            logFile = logFile,
        )
    }

    private fun bashProcess(scriptName: String, updateFolder: File, logFile: File): ProcessBuilder {
        val script = scriptFolder.resolve("datload-updater.sh")
        script.writeText(readScript(scriptName))
        val scriptToRun = scriptFolder.resolve("datload-updater.run.sh")
        scriptToRun.writeText(
            execInBash(
                scriptPath = script.path,
                updateFolder = updateFolder.path,
                installationFolder = installationFolder,
                logFile = logFile.path,
            )
        )
        return ProcessBuilder("bash", scriptToRun.path)
    }

    private fun executeScript() {
        val logFile = File(logDir, "update_log.txt").apply {
            parentFile.mkdirs()
        }
        val platform = Platform.getCurrentPlatform()
        require(platform is Platform.Desktop) { "platform: $platform not supported for updating by script" }
        val updateFolder = extractUpdate()
        val process = when (platform) {
            Platform.Desktop.Linux -> bashProcess("updater_linux.sh", updateFolder, logFile)
            Platform.Desktop.MacOS -> bashProcess("updater_macos.sh", updateFolder, logFile)
            Platform.Desktop.Windows -> windowsProcess(updateFolder, logFile)
        }
        process
            .withoutJPackageEnvVariable()
            .start()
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
