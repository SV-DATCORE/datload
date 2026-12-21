package com.svdatcore.datload.shared.torrent.engine.libtorrent

import com.frostwire.jlibtorrent.AddTorrentParams
import com.frostwire.jlibtorrent.Priority
import com.frostwire.jlibtorrent.SessionHandle
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.TcpEndpoint
import com.frostwire.jlibtorrent.TorrentFlags
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.TorrentInfo
import com.frostwire.jlibtorrent.TorrentStatus
import com.frostwire.jlibtorrent.swig.int_string_map
import com.frostwire.jlibtorrent.swig.peer_info
import com.svdatcore.core.util.tryAtomicMove
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import com.svdatcore.datload.shared.torrent.engine.TorrentProgress
import com.svdatcore.datload.shared.torrent.engine.TorrentTransfer
import java.io.File
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Downloads one torrent with a running session.
 *
 * @param adding a window may still be looking for the content of the same torrent, the engine only accepts it once
 */
internal class LibtorrentTransfer(
    private val session: SessionManager,
    private val transfer: TorrentTransfer,
    private val adding: Mutex,
    private val peerTimeout: Duration,
    private val takePeers: () -> List<TcpEndpoint>,
) {
    private val info = TorrentInfo(transfer.torrent.content)
    private val metadata get() = transfer.torrent.metadata

    suspend fun run(onProgress: suspend (TorrentProgress) -> Unit) {
        TorrentEvents.listen(session, info.infoHashes()) { events ->
            val torrent = adding.withLock { session.add(createParams()) }
            var isComplete = false
            try {
                follow(torrent, events, onProgress)
                isComplete = true
            } finally {
                withContext(NonCancellable) { if (isComplete) finish(torrent, events) else leave(torrent, events) }
            }
        }
    }

    private fun createParams(): AddTorrentParams {
        val params = readResumeFile() ?: AddTorrentParams.createInstance()
        params.torrentInfo(info)
        // the download may have been moved, and other files may have been chosen
        params.savePath(if (metadata.isFolder) transfer.output.path else transfer.output.parent)
        params.swig().set_renamed_files(createFileNames())
        params.filePriorities(createPriorities())
        // the engine stops writing after an error of the disk, and remembers it
        params.flags(
            params.flags()
                .and_(TorrentFlags.AUTO_MANAGED.inv())
                .and_(TorrentFlags.PAUSED.inv())
                .and_(TorrentFlags.UPLOAD_MODE.inv())
                .or_(TorrentFlags.DUPLICATE_IS_ERROR)
        )
        transfer.magnet?.let { params.addPeopleOf(AddTorrentParams.parseMagnetUri(it), takePeers()) }
        return params
    }

    private fun readResumeFile(): AddTorrentParams? = runCatching {
        // a resume file that can't be read only means that the files have to be checked
        if (transfer.resumeFile.isFile) AddTorrentParams.readResumeData(transfer.resumeFile.readBytes()) else null
    }.getOrNull()

    /**
     * Only our own names are used, the ones of the torrent can't be trusted.
     */
    private fun createFileNames(): int_string_map {
        val names = int_string_map()
        metadata.files.forEach { file ->
            names[file.index] =
                if (metadata.isFolder) file.path.replace('/', File.separatorChar) else transfer.output.name
        }
        return names
    }

    private fun createPriorities(): Array<Priority> {
        val wanted = metadata.selectedFiles(transfer.selection).map { it.index }.toSet()
        return Array(info.numFiles()) { if (it in wanted) Priority.NORMAL else Priority.IGNORE }
    }

    private suspend fun follow(
        torrent: TorrentHandle,
        events: TorrentEvents,
        onProgress: suspend (TorrentProgress) -> Unit,
    ) = coroutineScope {
        val limiting = launch {
            transfer.speedLimit.collect { torrent.setDownloadLimit(LibtorrentSession.limitOf(it)) }
        }
        var lastSave = TimeSource.Monotonic.markNow()
        var waitingSince = lastSave
        while (true) {
            val status = torrent.status()
            if (status.errorCode().isError) throw TorrentEvents.diskFailure(status.errorCode(), null)
            val progress = progressOf(torrent, status)
            onProgress(progress)
            if (status.isFinished && !progress.isChecking) break
            // Only time out the initial search. Checking a large disk or a slow transfer may take much longer.
            if (progress.isChecking || progress.peers > 0) {
                waitingSince = TimeSource.Monotonic.markNow()
            } else if (status.totalPayloadDownload() == 0L && waitingSince.elapsedNow() >= peerTimeout) {
                throw TorrentException(TorrentFailure.NO_PEERS, "No peers connected to start the download")
            }
            events.waitOrFail(POLL_INTERVAL)
            if (lastSave.elapsedNow() > SAVE_INTERVAL && !progress.isChecking) {
                saveResumeFile(torrent, events)
                lastSave = TimeSource.Monotonic.markNow()
            }
        }
        limiting.cancel()
    }

    private fun progressOf(torrent: TorrentHandle, status: TorrentStatus): TorrentProgress {
        if (status.state() in checkingStates) {
            return TorrentProgress((status.progress() * PRECISION).toLong(), PRECISION, isChecking = true)
        }
        // numPeers includes open sockets still waiting for the BitTorrent handshake.
        // Only inspect individual connections at startup, before any payload has arrived.
        val peers = if (status.numPeers() > 0 && status.totalPayloadDownload() == 0L) {
            torrent.peerInfo().count { (it.flags() and pendingConnectionFlags) == 0 }
        } else {
            status.numPeers()
        }
        return TorrentProgress(status.totalWantedDone(), status.totalWanted(), peers)
    }

    /**
     * Stops sharing. The file where the engine kept the pieces of unwanted files is of no use any more.
     */
    private suspend fun finish(torrent: TorrentHandle, events: TorrentEvents) {
        events.pause(torrent)
        session.remove(torrent, SessionHandle.DELETE_PARTFILE)
        events.awaitDeletion()
    }

    private suspend fun leave(torrent: TorrentHandle, events: TorrentEvents) {
        events.pause(torrent)
        saveResumeFile(torrent, events)
        session.remove(torrent)
    }

    private suspend fun saveResumeFile(torrent: TorrentHandle, events: TorrentEvents) {
        val data = events.askResumeFile(torrent) ?: return
        try {
            val temporary = transfer.resumeFile.resolveSibling("${transfer.resumeFile.name}.tmp")
            temporary.parentFile.mkdirs()
            temporary.writeBytes(data)
            temporary.tryAtomicMove(transfer.resumeFile)
        } catch (e: IOException) {
            // the files will have to be checked next time, nothing is lost
            e.printStackTrace()
        }
    }

    private companion object {
        val POLL_INTERVAL = 500.milliseconds
        val SAVE_INTERVAL = 60.seconds
        const val PRECISION = 10_000L
        val pendingConnectionFlags = peer_info.connecting.to_int() or peer_info.handshake.to_int()
        val checkingStates = setOf(TorrentStatus.State.CHECKING_FILES, TorrentStatus.State.CHECKING_RESUME_DATA)
    }
}

/** The trackers keep their tiers: the engine only asks the first tracker of a tier which answers. */
internal fun AddTorrentParams.addPeopleOf(magnet: AddTorrentParams, initialPeers: List<TcpEndpoint> = emptyList()) {
    val tiers = magnet.trackers().zip(magnet.trackerTiers()).toMap() + trackers().zip(trackerTiers())
    val allTrackers = (trackers() + magnet.trackers()).distinct()
    trackers(allTrackers)
    trackerTiers(allTrackers.map { tiers[it] ?: 0 })
    peers((peers() + magnet.peers() + initialPeers).distinctBy { it.toString() })
}
