package com.svdatcore.datload.shared.torrent.download

import com.svdatcore.datload.shared.torrent.album
import com.svdatcore.datload.shared.torrent.engine.TorrentEngine
import com.svdatcore.datload.shared.torrent.engine.TorrentProgress
import com.svdatcore.datload.shared.torrent.engine.TorrentTransfer
import com.svdatcore.datload.shared.torrent.metadata.Torrent
import com.svdatcore.datload.shared.torrent.torrentOf
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow

/**
 * writes real files, so that the tests see what the user would find on the disk
 */
class FakeTorrentEngine(
    var torrent: Torrent = torrentOf(album()),
    var onFetch: suspend () -> Unit = {},
    var onDownload: suspend FlowCollector<TorrentProgress>.(TorrentTransfer) -> Unit = { complete(it) },
) : TorrentEngine {
    val fetched = CopyOnWriteArrayList<String>()
    val transfers = CopyOnWriteArrayList<TorrentTransfer>()
    val stopped = CopyOnWriteArrayList<TorrentTransfer>()

    override suspend fun read(content: ByteArray): Torrent = Torrent(content, torrent.metadata)

    override suspend fun fetch(magnet: String): Torrent {
        fetched += magnet
        onFetch()
        return torrent
    }

    override fun download(transfer: TorrentTransfer): Flow<TorrentProgress> = flow {
        transfers += transfer
        try {
            onDownload(transfer)
        } finally {
            stopped += transfer
        }
    }

    companion object {
        fun TorrentTransfer.writeFiles(received: String = "x") {
            val metadata = torrent.metadata
            metadata.selectedFiles(selection).forEach { file ->
                val target = if (metadata.isFolder) output.resolve(file.path) else output
                target.parentFile.mkdirs()
                target.writeText(received.repeat(file.size.toInt()))
            }
        }

        suspend fun FlowCollector<TorrentProgress>.complete(transfer: TorrentTransfer) {
            val size = transfer.torrent.metadata.sizeOf(transfer.selection)
            transfer.writeFiles()
            emit(TorrentProgress(size, size, peers = 3))
        }

        suspend fun FlowCollector<TorrentProgress>.hang(transfer: TorrentTransfer, received: Long = 25) {
            val size = transfer.torrent.metadata.sizeOf(transfer.selection)
            transfer.writeFiles(received = "o")
            transfer.resumeFile.parentFile.mkdirs()
            transfer.resumeFile.writeText("resume")
            emit(TorrentProgress(received, size, peers = 2))
            awaitCancellation()
        }
    }
}
