package com.svdatcore.datload.shared.torrent.engine

import com.svdatcore.datload.shared.torrent.metadata.Torrent
import java.io.File
import kotlinx.coroutines.flow.Flow

/**
 * Every function may throw a [com.svdatcore.datload.shared.torrent.TorrentException].
 */
interface TorrentEngine {
    /**
     * @param content a .torrent file
     */
    suspend fun read(content: ByteArray): Torrent

    /**
     * Asks the people who share this torrent for its .torrent file.
     */
    suspend fun fetch(magnet: String): Torrent

    /**
     * Downloads until every wanted file is there, then closes them and stops sharing. When it is cancelled, what was
     * received is kept and [TorrentTransfer.resumeFile] lets the next call continue from there.
     */
    fun download(transfer: TorrentTransfer): Flow<TorrentProgress>
}

/**
 * @property output the folder of the torrent, or its only file
 * @property magnet where the torrent comes from: the link may know people that the .torrent file does not mention
 * @property selection indexes of the wanted files, null for all of them
 * @property speedLimit bytes per second, 0 for no limit
 */
class TorrentTransfer(
    val torrent: Torrent,
    val output: File,
    val magnet: String?,
    val selection: List<Int>?,
    val resumeFile: File,
    val speedLimit: Flow<Long>,
)

/**
 * @property wantedBytes a little more than the size of the wanted files when others are left out, as the torrent is cut
 * into pieces that can belong to several files
 * @property isChecking the files on the disk are being read to find what is missing
 */
data class TorrentProgress(
    val receivedBytes: Long,
    val wantedBytes: Long,
    val peers: Int = 0,
    val isChecking: Boolean = false,
) {
    val percent: Int get() = if (wantedBytes <= 0) 0 else (receivedBytes * 100 / wantedBytes).toInt()
}
