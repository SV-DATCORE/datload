package com.svdatcore.datload.shared.torrent.engine.libtorrent

import com.frostwire.jlibtorrent.AddTorrentParams
import com.frostwire.jlibtorrent.InfoHash
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.TcpEndpoint
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.TorrentInfo
import com.frostwire.jlibtorrent.swig.error_code
import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import com.svdatcore.datload.shared.torrent.engine.TorrentEngine
import com.svdatcore.datload.shared.torrent.engine.TorrentNetwork
import com.svdatcore.datload.shared.torrent.engine.TorrentProgress
import com.svdatcore.datload.shared.torrent.engine.TorrentTransfer
import com.svdatcore.datload.shared.torrent.metadata.Torrent
import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadata
import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadataBuilder
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * @param folder for the files of the engine itself
 * @param scope lives as long as the app
 */
class LibtorrentEngine(
    network: TorrentNetwork,
    scope: CoroutineScope,
    private val folder: File,
    private val fetchTimeout: Duration = 3.minutes,
    idleTime: Duration = 30.seconds,
    private val peerTimeout: Duration = 3.minutes,
) : TorrentEngine {
    private val session = LibtorrentSession(network, scope, idleTime)
    private val downloading: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val fetching = ConcurrentHashMap<String, Mutex>()

    // The job can re-read the .torrent from disk after the add window closes.
    private val recentPeers = LinkedHashMap<String, RecentPeers>()

    private class RecentPeers(val endpoints: List<TcpEndpoint>) {
        val found = TimeSource.Monotonic.markNow()
    }

    private fun rememberPeers(hash: String, peers: List<TcpEndpoint>) = synchronized(recentPeers) {
        if (peers.isEmpty()) return@synchronized
        recentPeers[hash] = RecentPeers(peers)
        if (recentPeers.size > 16) recentPeers.remove(recentPeers.keys.first())
    }

    private fun takePeers(hash: String): List<TcpEndpoint> = synchronized(recentPeers) {
        recentPeers.remove(hash)?.takeIf { it.found.elapsedNow() < 1.hours }?.endpoints.orEmpty()
    }

    override suspend fun read(content: ByteArray): Torrent = withContext(Dispatchers.IO) {
        LibtorrentSession.withEngine {
            try {
                Torrent(content, metadataOf(TorrentInfo(content)))
            } catch (e: IllegalArgumentException) {
                throw TorrentException(TorrentFailure.INVALID_TORRENT, "This is not a valid .torrent file", e)
            }
        }
    }

    private fun metadataOf(info: TorrentInfo): TorrentMetadata {
        val files = info.files()
        return TorrentMetadataBuilder.build(
            infoHash = info.infoHashes().best.toHex(),
            name = info.name(),
            rawFiles = List(files.numFiles()) { index ->
                TorrentMetadataBuilder.RawFile(files.filePath(index), files.fileSize(index), files.padFileAt(index))
            },
        )
    }

    override suspend fun fetch(magnet: String): Torrent = withContext(Dispatchers.IO) {
        val link = TorrentLink.parse(magnet) as? TorrentLink.Magnet
            ?: throw TorrentException(TorrentFailure.INVALID_LINK, "This is not a magnet link")
        session.use { running ->
            lockOf(link.infoHash).withLock {
                val fetched = LibtorrentFetch(running, emptyFolder(), fetchTimeout).run(link.uri)
                val torrent = read(fetched.content)
                rememberPeers(torrent.metadata.infoHash, fetched.peers)
                torrent
            }
        }
    }

    override fun download(transfer: TorrentTransfer): Flow<TorrentProgress> = flow {
        val hash = transfer.torrent.metadata.infoHash
        if (!downloading.add(hash)) {
            throw TorrentException(TorrentFailure.ALREADY_DOWNLOADING, "This torrent is already being downloaded")
        }
        try {
            session.use { running ->
                val task = LibtorrentTransfer(running, transfer, lockOf(hash), peerTimeout) { takePeers(hash) }
                task.run { emit(it) }
            }
        } finally {
            downloading.remove(hash)
        }
    }.flowOn(Dispatchers.IO)

    private fun lockOf(hash: String): Mutex = fetching.computeIfAbsent(hash) { Mutex() }

    private fun emptyFolder(): File = folder.resolve("fetch").apply { mkdirs() }
}

/**
 * the one of the engine writes a warning each time nothing is found
 */
internal fun SessionManager.findRunning(hashes: InfoHash): TorrentHandle? {
    return swig().find_torrent(hashes.best.swig())?.takeIf { it.is_valid }?.let(::TorrentHandle)
}

/**
 * @throws TorrentException
 */
internal fun SessionManager.add(params: AddTorrentParams): TorrentHandle {
    val error = error_code()
    val handle = swig().add_torrent(params.swig(), error)
    if (error.value() == 0) return TorrentHandle(handle)
    if (findRunning(params.infoHashes) != null) {
        throw TorrentException(TorrentFailure.ALREADY_DOWNLOADING, "This torrent is already being downloaded")
    }
    throw TorrentException(TorrentFailure.UNKNOWN, error.message())
}
