package com.svdatcore.datload.shared.torrent.metadata

/**
 * Turns the names found in a torrent into names that can be used, see [TorrentPaths].
 */
object TorrentMetadataBuilder {
    /**
     * @property path as the torrent gives it, starting with the name of the torrent when it has several files
     * @property isPadding empty space that only exists to align the next file, it is never written
     */
    class RawFile(val path: String, val size: Long, val isPadding: Boolean = false)

    fun build(infoHash: String, name: String, rawFiles: List<RawFile>): TorrentMetadata {
        val isFolder = rawFiles.size > 1 || rawFiles.any { it.path.contains('/') || it.path.contains('\\') }
        val realFiles = rawFiles.withIndex().filter { !it.value.isPadding }
        val paths = realFiles.map { (_, file) ->
            TorrentPaths.safePath(if (isFolder) withoutRoot(file.path) else file.path)
        }
        val files = realFiles.zip(TorrentPaths.distinct(paths)) { (index, file), path ->
            TorrentFile(index, path, file.size)
        }
        return TorrentMetadata(
            infoHash = infoHash,
            name = TorrentPaths.safeName(if (isFolder) name else name.ifBlank { files.first().path }),
            isFolder = isFolder,
            files = files,
        )
    }

    private fun withoutRoot(path: String): String {
        val end = path.indexOfFirst { it == '/' || it == '\\' }
        return if (end < 0) path else path.substring(end + 1)
    }
}
