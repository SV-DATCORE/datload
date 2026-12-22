package com.svdatcore.datload.shared.torrent.download

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.util.tryAtomicMove
import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadata
import java.io.File
import java.io.IOException
import kotlinx.serialization.json.Json

/**
 * What the app remembers about a torrent, out of sight of the user.
 *
 * The list of files is also kept in a form that can be read without the engine: a finished torrent needs it when the
 * user deletes it, see [TorrentOutput].
 */
class TorrentWorkFolder(private val folder: File) {
    private val contentFile = folder.resolve("content.torrent")
    private val metadataFile = folder.resolve("metadata.json")
    private val receivedFile = folder.resolve("received")

    /**
     * written by the engine
     */
    val resumeFile: File = folder.resolve("resume")

    fun save(content: ByteArray, metadata: TorrentMetadata) {
        write(contentFile, content)
        write(metadataFile, json.encodeToString(TorrentMetadata.serializer(), metadata).encodeToByteArray())
    }

    /**
     * false until the torrent is found, or when the link was changed since then
     */
    val hasContent: Boolean get() = contentFile.isFile

    fun readContent(): ByteArray? = read(contentFile)

    /**
     * The list of files stays: they are the ones to delete with the download.
     */
    fun forgetContent() {
        contentFile.delete()
    }

    fun readMetadata(): TorrentMetadata? {
        val text = read(metadataFile)?.decodeToString() ?: return null
        return runCatching { json.decodeFromString(TorrentMetadata.serializer(), text) }.getOrNull()
    }

    fun saveReceivedBytes(bytes: Long) = write(receivedFile, bytes.toString().encodeToByteArray())

    fun readReceivedBytes(): Long = read(receivedFile)?.decodeToString()?.trim()?.toLongOrNull() ?: 0

    /**
     * the received files are complete or gone
     */
    fun forgetProgress() {
        resumeFile.delete()
        receivedFile.delete()
    }

    fun delete() {
        folder.deleteRecursively()
    }

    private fun read(file: File): ByteArray? {
        return try {
            if (file.isFile) file.readBytes() else null
        } catch (_: IOException) {
            // the content can be found again from the link
            null
        }
    }

    /**
     * the app may be stopped at any time, a half written file must not replace a good one
     */
    private fun write(file: File, content: ByteArray) {
        folder.mkdirs()
        val temporary = folder.resolve("${file.name}.tmp")
        temporary.writeBytes(content)
        temporary.tryAtomicMove(file)
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun of(downloadManager: DownloadManager, id: Long): TorrentWorkFolder {
            return TorrentWorkFolder(downloadManager.downloadDataFolder.resolve(id.toString()))
        }
    }
}
