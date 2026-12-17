package com.svdatcore.datload.shared.torrent

import com.svdatcore.datload.shared.torrent.metadata.Torrent
import com.svdatcore.datload.shared.torrent.metadata.TorrentFile
import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadata
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList

const val HASH = "dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c"
const val MAGNET = "magnet:?xt=urn:btih:$HASH&dn=Album"

fun album(name: String = "Album", hash: String = HASH) = TorrentMetadata(
    infoHash = hash,
    name = name,
    isFolder = true,
    files = listOf(
        TorrentFile(0, "1.mp3", 10),
        TorrentFile(1, "covers/front.jpg", 20),
        TorrentFile(2, "covers/large/back.jpg", 30),
    ),
)

fun singleFile(name: String = "ubuntu.iso") = TorrentMetadata(
    infoHash = HASH, name = name, isFolder = false, files = listOf(TorrentFile(0, name, 60)),
)

fun torrentOf(metadata: TorrentMetadata) = Torrent("content of ${metadata.name}".encodeToByteArray(), metadata)

/**
 * folders that are deleted at the end of the tests
 */
class TestFolders {
    private val folders = CopyOnWriteArrayList<File>()
    fun create(): File = Files.createTempDirectory("datload-torrent").toFile().canonicalFile.also { folders += it }
    fun deleteAll() = folders.forEach { it.deleteRecursively() }
}

fun File.relativeFiles(): List<String> {
    return walk().filter { it.isFile }.map { it.relativeTo(this).invariantSeparatorsPath }.sorted().toList()
}
