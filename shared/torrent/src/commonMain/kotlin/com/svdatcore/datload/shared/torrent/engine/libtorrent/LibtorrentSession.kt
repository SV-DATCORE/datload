package com.svdatcore.datload.shared.torrent.engine.libtorrent

import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.SessionParams
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import com.svdatcore.datload.shared.torrent.engine.TorrentNetwork
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The engine listens to the network and talks to strangers: it only runs while a torrent needs it.
 *
 * @param idleTime how long it stays after that, because starting takes time and the people it found are forgotten
 */
internal class LibtorrentSession(
    private val network: TorrentNetwork,
    private val scope: CoroutineScope,
    private val idleTime: Duration,
) {
    private val lock = Mutex()
    private var users = 0
    private var running: SessionManager? = null
    private var limiting: Job? = null
    private var stopping: Job? = null

    suspend fun <T> use(block: suspend (SessionManager) -> T): T {
        val session = acquire()
        try {
            return block(session)
        } finally {
            withContext(NonCancellable) { release() }
        }
    }

    private suspend fun acquire(): SessionManager = lock.withLock {
        stopping?.cancel()
        val settings = withEngine { settingsOf(network, network.proxy()) }
        val session = running?.also { it.applySettings(settings) }
            ?: withEngine { start(SessionParams(settings)) }
        users++
        session
    }

    private fun start(params: SessionParams): SessionManager {
        // a memory mapped file that can't be written stops the whole app instead of giving an error
        params.setPreadDiskIO()
        val session = SessionManager()
        session.start(params)
        running = session
        limiting = scope.launch {
            network.downloadLimit.collect { session.downloadRateLimit(limitOf(it)) }
        }
        return session
    }

    private suspend fun release() = lock.withLock {
        users--
        if (users > 0) return@withLock
        stopping = scope.launch(Dispatchers.IO) {
            delay(idleTime)
            lock.withLock { if (users == 0) withContext(NonCancellable) { stop() } }
        }
    }

    private fun stop() {
        limiting?.cancel()
        limiting = null
        running?.stop()
        running = null
    }

    companion object {
        /**
         * The engine is a program made for each system: it does not exist for Windows on ARM, and an antivirus may
         * remove it.
         */
        suspend fun <T> withEngine(block: suspend () -> T): T {
            return try {
                block()
            } catch (e: LinkageError) {
                throw TorrentException(TorrentFailure.ENGINE_UNAVAILABLE, "The torrent engine can't run here", e)
            }
        }

        /**
         * for the engine, 0 means no limit too
         */
        fun limitOf(bytesPerSecond: Long): Int = bytesPerSecond.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    }
}
