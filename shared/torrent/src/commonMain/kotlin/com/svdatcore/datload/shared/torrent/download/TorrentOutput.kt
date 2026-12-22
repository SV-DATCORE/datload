package com.svdatcore.datload.shared.torrent.download

import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadata
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * The files of a torrent where the user wants them.
 *
 * @property metadata null when the list of the files is lost
 */
class TorrentOutput(private val output: File, private val metadata: TorrentMetadata?) {
    /**
     * @return the files of the torrent which are on the disk, null when their list is lost
     */
    fun getFiles(): List<File>? {
        if (metadata == null) return null
        val files = if (metadata.isFolder) metadata.files.map { output.resolve(it.path) } else listOf(output)
        return files.filter(File::isFile)
    }

    /**
     * Only deletes the files of the torrent: the user may have added others to its folder.
     */
    fun delete() {
        when {
            metadata == null -> return
            metadata.isFolder -> deleteFolder(metadata)
            output.isFile -> deleteFile(output)
        }
    }

    private fun deleteFolder(metadata: TorrentMetadata) {
        if (!output.isDirectory) return
        metadata.files.forEach { deleteFile(output.resolve(it.path)) }
        output.listFiles { file -> file.isFile && partFileName.matches(file.name) }.orEmpty().forEach(::deleteFile)
        metadata.files.asSequence()
            .flatMap { file -> parentsOf(file.path) }
            .distinct()
            .sortedByDescending { it.length }
            .forEach { deleteIfEmpty(output.resolve(it)) }
        deleteIfEmpty(output)
    }

    private fun parentsOf(path: String): Sequence<String> {
        return generateSequence(path.substringBeforeLast('/', "")) { it.substringBeforeLast('/', "") }
            .takeWhile { it.isNotEmpty() }
    }

    private fun deleteIfEmpty(folder: File) {
        if (folder.isDirectory && folder.list()?.isEmpty() == true) folder.delete()
    }

    /**
     * an antivirus or the preview of the explorer can hold a file for a moment
     */
    private fun deleteFile(file: File) {
        repeat(DELETE_ATTEMPTS) { attempt ->
            if (!file.exists() || file.delete()) return
            if (attempt < DELETE_ATTEMPTS - 1) Thread.sleep(DELETE_RETRY_DELAY)
        }
    }

    /**
     * @throws IOException
     */
    fun moveTo(destination: File) {
        if (!output.exists() || output == destination) return
        if (destination.exists()) throw IOException("$destination already exists")
        destination.parentFile?.mkdirs()
        try {
            Files.move(output.toPath(), destination.toPath())
        } catch (_: IOException) {
            // the folders can only be moved by the system on the same disk
            copyThenDelete(output.toPath(), destination.toPath())
        }
    }

    private fun copyThenDelete(source: Path, destination: Path) {
        try {
            Files.walk(source).use { paths ->
                paths.forEach { path ->
                    val target = destination.resolve(source.relativize(path).toString())
                    Files.copy(path, target, StandardCopyOption.COPY_ATTRIBUTES, StandardCopyOption.REPLACE_EXISTING)
                }
            }
        } catch (e: IOException) {
            destination.toFile().deleteRecursively()
            throw e
        }
        source.toFile().deleteRecursively()
    }

    private companion object {
        const val DELETE_ATTEMPTS = 5
        const val DELETE_RETRY_DELAY = 100L

        // where the engine keeps the pieces that also belong to files that are not wanted
        val partFileName = Regex("""\.[0-9a-f]{40}\.parts""")
    }
}
