package com.svdatcore.datload.shared.torrent.engine.libtorrent

import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.SessionParams
import com.svdatcore.core.downloader.connection.proxy.Proxy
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
    private var following: Job? = null
    private var usedProxy: Proxy? = null

    /** the proxy is not known: connecting without it would show what it hides */
    private var isBlocked = false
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
        val proxy = network.proxy()
        val session = running?.also { it.use(proxy) } ?: withEngine { start(proxy) }
        users++
        session
    }

    private fun start(proxy: Proxy?): SessionManager {
        val params = SessionParams(settingsOf(network, proxy))
        // a memory mapped file that can't be written stops the whole app instead of giving an error
        params.setPreadDiskIO()
        val session = SessionManager()
        session.start(params)
        running = session
        usedProxy = proxy
        isBlocked = false
        following = scope.launch {
            launch { network.downloadLimit.collect { session.downloadRateLimit(limitOf(it)) } }
            launch { network.proxyChanges.collect { followProxy(session) } }
        }
        return session
    }

    private suspend fun followProxy(session: SessionManager) = lock.withLock {
        if (running !== session) return@withLock
        try {
            session.use(network.proxy())
        } catch (e: TorrentException) {
            println("WARNING: the torrents wait, ${e.message}")
            session.pause()
            isBlocked = true
        }
    }

    /**
     * The engine only uses its new settings for the next connections: the ones that go around the proxy must end.
     */
    private fun SessionManager.use(proxy: Proxy?) {
        if (proxy == usedProxy && !isBlocked) return
        pause()
        applySettings(settingsOf(network, proxy))
        usedProxy = proxy
        isBlocked = false
        resume()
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
        following?.cancel()
        following = null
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
