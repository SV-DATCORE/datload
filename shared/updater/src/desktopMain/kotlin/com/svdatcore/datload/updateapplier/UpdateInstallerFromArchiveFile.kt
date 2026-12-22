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
 * 2. move the installed app files aside
 * 3. copy [folderToExtractUpdate] into [installationFolder], or put the old files back if it is not possible
 * 4. remove the old files and [folderToExtractUpdate]
 * 5. start the app again, unless the user has just quit it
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

    internal fun extractUpdate(): File {
        // an update that could not be installed stays there, its files must not be mixed with the ones of the next version
        folderToExtractUpdate.deleteRecursively()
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

    private fun windowsProcess(updateFolder: File, logFile: File, afterUpdate: AfterUpdate): ProcessBuilder {
        return WindowsUpdaterScript.prepare(
            script = readScript("updater_windows.bat"),
            scriptFolder = scriptFolder,
            updateFolder = updateFolder,
            installationFolder = File(installationFolder),
            logFile = logFile,
            afterUpdate = afterUpdate,
        )
    }

    private fun bashProcess(
        scriptName: String,
        updateFolder: File,
        logFile: File,
        afterUpdate: AfterUpdate,
    ): ProcessBuilder {
        return BashUpdaterScript.prepare(
            script = readScript(scriptName),
            scriptFolder = scriptFolder,
            updateFolder = updateFolder,
            installationFolder = File(installationFolder),
            logFile = logFile,
            afterUpdate = afterUpdate,
        )
    }

    override fun installUpdate(afterUpdate: AfterUpdate, canStopApp: () -> Boolean): Boolean {
        val logFile = File(logDir, "update_log.txt").apply {
            parentFile.mkdirs()
        }
        val platform = Platform.getCurrentPlatform()
        require(platform is Platform.Desktop) { "platform: $platform not supported for updating by script" }
        val updateFolder = extractUpdate()
        val process = when (platform) {
            Platform.Desktop.Linux -> bashProcess("updater_linux.sh", updateFolder, logFile, afterUpdate)
            Platform.Desktop.MacOS -> bashProcess("updater_macos.sh", updateFolder, logFile, afterUpdate)
            Platform.Desktop.Windows -> windowsProcess(updateFolder, logFile, afterUpdate)
        }
        // the extraction takes a while, but the script stops the app at once
        if (!canStopApp()) return false
        process
            .withoutJPackageEnvVariable()
            .start()
        return true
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
