package com.svdatcore.datload.shared.torrent.metadata

import kotlinx.serialization.Serializable

/**
 * @property index the place of the file in the torrent, this is how the engine knows it
 * @property path inside the folder of the torrent, with `/` between the names
 */
@Serializable
data class TorrentFile(val index: Int, val path: String, val size: Long)

/**
 * What a torrent contains, with names that can be written on the disk.
 *
 * @property isFolder false when the torrent is only one file, it has then no folder of its own
 */
@Serializable
data class TorrentMetadata(
    val infoHash: String,
    val name: String,
    val isFolder: Boolean,
    val files: List<TorrentFile>,
) {
    /**
     * @param selection indexes of the files, null for all of them
     */
    fun selectedFiles(selection: Collection<Int>?): List<TorrentFile> {
        if (selection == null) return files
        val wanted = selection.toSet()
        return files.filter { it.index in wanted }
    }

    fun sizeOf(selection: Collection<Int>?): Long = selectedFiles(selection).sumOf { it.size }
}

/**
 * @property content the .torrent file, the engine needs it
 */
class Torrent(val content: ByteArray, val metadata: TorrentMetadata)
