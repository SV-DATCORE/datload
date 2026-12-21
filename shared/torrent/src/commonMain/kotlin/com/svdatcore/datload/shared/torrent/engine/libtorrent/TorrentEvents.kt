package com.svdatcore.datload.shared.torrent.engine.libtorrent

import com.frostwire.jlibtorrent.AddTorrentParams
import com.frostwire.jlibtorrent.AlertListener
import com.frostwire.jlibtorrent.Entry
import com.frostwire.jlibtorrent.ErrorCode
import com.frostwire.jlibtorrent.InfoHash
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.alerts.Alert
import com.frostwire.jlibtorrent.alerts.AlertType
import com.frostwire.jlibtorrent.alerts.FileErrorAlert
import com.frostwire.jlibtorrent.alerts.SaveResumeDataAlert
import com.frostwire.jlibtorrent.alerts.TorrentAlert
import com.frostwire.jlibtorrent.alerts.TorrentDeleteFailedAlert
import com.frostwire.jlibtorrent.alerts.TorrentDeletedAlert
import com.frostwire.jlibtorrent.alerts.TorrentErrorAlert
import com.frostwire.jlibtorrent.swig.libtorrent
import com.frostwire.jlibtorrent.swig.resume_data_flags_t
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What the engine says about one torrent. It says it on its own thread, and what it gives can only be read there.
 *
 * @param hashes the engine names the torrents after them
 */
internal class TorrentEvents(hashes: InfoHash) : AlertListener {
    private val v1 = if (hashes.hasV1()) hashes.v1.toHex() else null
    private val v2 = if (hashes.hasV2()) hashes.v2.toHex() else null
    private val best = hashes.best.toHex()
    private val failure = CompletableDeferred<TorrentException>()
    private val paused = Channel<Unit>(Channel.CONFLATED)
    private val deleted = CompletableDeferred<Unit>()

    // null when there is nothing to save
    private val savedData = Channel<Any?>(Channel.CONFLATED)

    @Volatile
    private var serialize: (AddTorrentParams) -> Any = ::resumeFileOf

    override fun types(): IntArray = handledTypes

    override fun alert(alert: Alert<*>) {
        if (alert is TorrentDeletedAlert) {
            if (isOurs(alert.infoHashes)) deleted.complete(Unit)
            return
        }
        if (alert is TorrentDeleteFailedAlert) {
            // the only file that is deleted is the one of the engine, the torrent itself is complete
            if (alert.infoHash.toHex() == best) deleted.complete(Unit)
            return
        }
        if (alert !is TorrentAlert<*>) return
        val handle = alert.handle()
        if (!handle.isValid || !isOurs(handle.infoHashes())) return
        when (alert) {
            is SaveResumeDataAlert -> savedData.trySend(read(alert.params()))
            is FileErrorAlert -> failure.complete(diskFailure(alert.error(), alert.filename()))
            is TorrentErrorAlert -> failure.complete(diskFailure(alert.error(), alert.filename()))
            else -> when (alert.type()) {
                AlertType.TORRENT_PAUSED -> paused.trySend(Unit)
                AlertType.SAVE_RESUME_DATA_FAILED -> savedData.trySend(null)
                else -> Unit
            }
        }
    }

    private fun isOurs(hashes: InfoHash): Boolean {
        return v1 != null && hashes.hasV1() && hashes.v1.toHex() == v1 ||
                v2 != null && hashes.hasV2() && hashes.v2.toHex() == v2
    }

    private fun read(params: AddTorrentParams): Any? {
        return runCatching { serialize(params) }.onFailure { it.printStackTrace() }.getOrNull()
    }

    /**
     * Waits a little, or less when something goes wrong.
     */
    suspend fun waitOrFail(duration: Duration) {
        withTimeoutOrNull(duration) { failure.await() }?.let { throw it }
    }

    suspend fun pause(handle: TorrentHandle) {
        paused.tryReceive()
        handle.pause()
        // an error has already stopped it, the engine does not say it again
        if (handle.status().errorCode().isError) return
        // every file is closed once the engine answers
        withTimeoutOrNull(ANSWER_TIMEOUT) { paused.receive() }
    }

    /**
     * how to continue later
     */
    suspend fun askResumeFile(handle: TorrentHandle): ByteArray? {
        return ask(handle, TorrentHandle.FLUSH_DISK_CACHE, ::resumeFileOf)
    }

    /**
     * null when the people who share it have not sent it yet
     */
    suspend fun askTorrentFile(handle: TorrentHandle): FetchedTorrent? {
        return ask(handle, TorrentHandle.SAVE_INFO_DICT) { params ->
            // The .torrent format omits peers. Copy them before the native alert is released.
            val peers = params.peers().take(50).map { it.clone() }
            FetchedTorrent(torrentFileOf(params), peers)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> ask(
        handle: TorrentHandle,
        flags: resume_data_flags_t,
        serialize: (AddTorrentParams) -> T,
    ): T? {
        this.serialize = serialize
        savedData.tryReceive()
        handle.saveResumeData(flags)
        return withTimeoutOrNull(ANSWER_TIMEOUT) { savedData.receive() } as T?
    }

    suspend fun awaitDeletion() {
        withTimeoutOrNull(ANSWER_TIMEOUT) { deleted.await() }
    }

    companion object {
        private val ANSWER_TIMEOUT = 15.seconds
        private val handledTypes = listOf(
            AlertType.SAVE_RESUME_DATA, AlertType.SAVE_RESUME_DATA_FAILED, AlertType.TORRENT_PAUSED,
            AlertType.TORRENT_DELETED, AlertType.TORRENT_DELETE_FAILED, AlertType.TORRENT_ERROR, AlertType.FILE_ERROR,
        ).map { it.swig() }.toIntArray()

        // ENOSPC, ERROR_HANDLE_DISK_FULL and ERROR_DISK_FULL
        private val diskFullCodes = setOf(28, 39, 112)

        private fun resumeFileOf(params: AddTorrentParams) = AddTorrentParams.writeResumeData(params).bencode()

        /**
         * The new kind of torrents has more checksums, which are only sent during the download.
         */
        private fun torrentFileOf(params: AddTorrentParams): ByteArray {
            return Entry(libtorrent.write_torrent_file(params.swig(), libtorrent.getAllow_missing_piece_layer())).bencode()
        }

        fun diskFailure(error: ErrorCode, file: String?): TorrentException {
            val failure = if (error.value() in diskFullCodes) TorrentFailure.DISK_FULL else TorrentFailure.DISK_ERROR
            return TorrentException(failure, listOfNotNull(error.message(), file).joinToString(": "))
        }

        suspend fun <T> listen(session: SessionManager, hashes: InfoHash, block: suspend (TorrentEvents) -> T): T {
            val events = TorrentEvents(hashes)
            session.addListener(events)
            try {
                return block(events)
            } finally {
                session.removeListener(events)
            }
        }
    }
}
