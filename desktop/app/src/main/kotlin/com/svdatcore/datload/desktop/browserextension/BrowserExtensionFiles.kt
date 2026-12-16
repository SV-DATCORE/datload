package com.svdatcore.datload.desktop.browserextension

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.zip.ZipInputStream

/** Created by the task `packBrowserExtension` of the desktop app. */
private const val PACKAGE_RESOURCE = "/browser-extension/browser-extension.zip"

// the extension reads the same names to know that it has to reload, see SelfReload.ts
private const val BUILD_ID_FILE = "build-id.txt"
private const val MANIFEST_FILE = "manifest.json"
private const val ASSETS_FOLDER = "assets/"
private const val TEMPORARY_SUFFIX = ".tmp"

// an antivirus or the browser may hold a file for a moment
private const val REPLACE_ATTEMPTS = 5
private const val REPLACE_RETRY_DELAY_MS = 200L

enum class BrowserExtensionUpdate {
    /** This app was built without the extension. */
    NotPackaged,

    /** The folder did not exist: the user still has to add it to the browser. */
    Installed,
    Updated,
    AlreadyUpToDate,
}

/**
 * Keeps a folder with the extension that comes with this version of the app.
 *
 * Browsers load the extension from that folder, so its path must never change. They can read it at any moment, even
 * while it is being updated: the order of the changes matters, see [sortedInWritingOrder].
 */
class BrowserExtensionFiles(
    val directory: File,
    private val replaceFile: (from: Path, to: Path) -> Unit = ::moveAtomically,
    private val openPackage: () -> InputStream?,
) {
    fun update(): BrowserExtensionUpdate {
        val files = openPackage()?.use(::readPackage) ?: return BrowserExtensionUpdate.NotPackaged
        val packagedBuildId = files[BUILD_ID_FILE]?.decodeToString()?.trim()
            ?: throw IOException("the packaged browser extension has no $BUILD_ID_FILE")
        val installedBuildId = readInstalledBuildId()
        if (installedBuildId == packagedBuildId && files.keys.all { directory.resolve(it).isFile }) {
            // not earlier: after an update, opened pages may still need them until the browser reloads the extension
            deleteFilesOfOldVersions(files.keys)
            return BrowserExtensionUpdate.AlreadyUpToDate
        }
        files.keys.sortedInWritingOrder().forEach { name -> write(name, files.getValue(name)) }
        return if (installedBuildId == null) BrowserExtensionUpdate.Installed else BrowserExtensionUpdate.Updated
    }

    private fun readInstalledBuildId(): String? =
        directory.resolve(BUILD_ID_FILE).takeIf { it.isFile }?.readText()?.trim()

    private fun readPackage(stream: InputStream): Map<String, ByteArray> = buildMap {
        ZipInputStream(stream).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                val root = directory.toPath().toAbsolutePath().normalize()
                if (!root.resolve(entry.name).normalize().startsWith(root)) {
                    throw IOException("the packaged browser extension has a file out of its folder: ${entry.name}")
                }
                put(entry.name, zip.readBytes())
            }
        }
    }

    /** The browser sees the old file or the new one, never a part of it. */
    private fun write(name: String, content: ByteArray) {
        val target = directory.resolve(name)
        Files.createDirectories(target.parentFile.toPath())
        val temporary = target.resolveSibling(target.name + TEMPORARY_SUFFIX)
        temporary.writeBytes(content)
        replaceWithRetries(temporary.toPath(), target.toPath())
    }

    private fun replaceWithRetries(from: Path, to: Path) {
        repeat(REPLACE_ATTEMPTS - 1) {
            try {
                return replaceFile(from, to)
            } catch (_: IOException) {
                Thread.sleep(REPLACE_RETRY_DELAY_MS)
            }
        }
        replaceFile(from, to)
    }

    private fun deleteFilesOfOldVersions(currentFiles: Set<String>) {
        directory.walkBottomUp()
            .filter { it.isFile && it.relativeTo(directory).invariantSeparatorsPath !in currentFiles }
            .forEach { it.delete() }
    }

    companion object {
        fun packagedWithTheApp(directory: File) = BrowserExtensionFiles(directory) {
            BrowserExtensionFiles::class.java.getResourceAsStream(PACKAGE_RESOURCE)
        }
    }
}

private fun moveAtomically(from: Path, to: Path) {
    Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
}

/**
 * Files that the others refer to come first, then the manifest, then the id that tells the extension to reload.
 * The names in `assets` change with their content, so the new ones do not disturb the version that is running.
 */
internal fun Collection<String>.sortedInWritingOrder(): List<String> = sortedWith(
    compareBy(
        { name ->
            when {
                name.startsWith(ASSETS_FOLDER) -> 0
                name == MANIFEST_FILE -> 2
                name == BUILD_ID_FILE -> 3
                else -> 1
            }
        },
        { it },
    )
)
