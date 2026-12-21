package com.svdatcore.datload.shared.torrent.engine.libtorrent

import com.frostwire.jlibtorrent.AddTorrentParams
import com.frostwire.jlibtorrent.SessionHandle
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.TcpEndpoint
import com.frostwire.jlibtorrent.TorrentFlags
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.withTimeoutOrNull

internal class FetchedTorrent(val content: ByteArray, val peers: List<TcpEndpoint>)

/**
 * Gets the .torrent file of a magnet link from the people who have it, without downloading anything else.
 *
 * @param folder where the engine would write, it stays empty
 */
internal class LibtorrentFetch(
    private val session: SessionManager,
    private val folder: File,
    private val timeout: Duration,
) {
    suspend fun run(magnet: String): FetchedTorrent {
        val params = try {
            AddTorrentParams.parseMagnetUri(magnet)
        } catch (e: IllegalArgumentException) {
            throw TorrentException(TorrentFailure.INVALID_LINK, "This magnet link is not valid", e)
        }
        return TorrentEvents.listen(session, params.infoHashes) { events ->
            // it may be downloading at the moment
            val running = session.findRunning(params.infoHashes)
            val torrent = running ?: session.add(params.apply { prepare() })
            try {
                withTimeoutOrNull(timeout) {
                    while (!torrent.status().hasMetadata()) events.waitOrFail(POLL_INTERVAL)
                    events.askTorrentFile(torrent)
                } ?: throw TorrentException(TorrentFailure.NO_PEERS, "Nobody answered with the content of this torrent")
            } finally {
                if (running == null) session.remove(torrent, SessionHandle.DELETE_FILES)
            }
        }
    }

    private fun AddTorrentParams.prepare() {
        savePath(folder.path)
        flags(
            flags()
                .and_(TorrentFlags.AUTO_MANAGED.inv())
                .and_(TorrentFlags.PAUSED.inv())
                // none of the files is downloaded
                .or_(TorrentFlags.UPLOAD_MODE)
                .or_(TorrentFlags.DUPLICATE_IS_ERROR)
        )
    }

    private companion object {
        val POLL_INTERVAL = 250.milliseconds
    }
}
