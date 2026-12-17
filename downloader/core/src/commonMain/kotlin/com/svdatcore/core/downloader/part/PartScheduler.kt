package com.svdatcore.core.downloader.part

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Gives a part to every allowed connection, for as long as something remains to be downloaded.
 */
internal class PartScheduler<T : PartDownloader<*>>(
    private val getPartDownloaders: () -> List<T>,
    private val getConnectionCount: () -> Int,
    /** a part that no connection downloads yet, null when there is none */
    private val getNextPart: () -> T?,
    /** false when the server can only send the whole file again */
    private val canReconnect: () -> Boolean,
    /** there are more connections than allowed */
    private val onTooManyConnections: suspend (working: List<T>, excess: Int) -> Unit,
) {
    private val fillLock = Mutex()
    private val mustFill = AtomicBoolean(false)
    private val freedConnections = AtomicInteger(0)

    @Volatile
    private var lastFinishedPartAt: Long? = null

    /** A part is completed, its connection is available for another one. */
    fun onPartFinished() {
        lastFinishedPartAt = System.nanoTime()
        freedConnections.incrementAndGet()
    }

    /**
     * Starts the parts that the allowed connections can download.
     * A call made during another one is never lost: the connection that it announces would stay unused.
     */
    suspend fun fillConnections() {
        mustFill.set(true)
        while (mustFill.get() && fillLock.tryLock()) {
            try {
                while (mustFill.getAndSet(false)) {
                    startMissingParts()
                }
            } finally {
                fillLock.unlock()
            }
        }
    }

    /** Never ends: the caller cancels it with the download. */
    suspend fun watch(): Nothing {
        while (true) {
            delay(WATCH_INTERVAL)
            reconnectSilentParts()
            // a part that was too short to be shared may have become the slowest one
            fillConnections()
        }
    }

    /** When the server still sends something, the errors of the other parts don't mean that it is unavailable. */
    fun hasReceivedRecently(): Boolean {
        val lastReceivedAt = getPartDownloaders()
            .mapNotNull { it.meter.lastReceivedAt }
            .plus(listOfNotNull(lastFinishedPartAt))
            .maxOrNull() ?: return false
        return since(lastReceivedAt) < RECENT
    }

    /** The server is busy and gives nothing, not even to one connection. */
    fun isRefusedByBusyServer(): Boolean =
        !hasReceivedRecently() && getPartDownloaders().any { it.isWorking && it.isLastErrorARefusal }

    private suspend fun startMissingParts() {
        val freed = freedConnections.getAndSet(0)
        val working = getPartDownloaders().filter { it.isWorking }
        val missing = getConnectionCount() - working.size
        if (missing < 0) {
            onTooManyConnections(working, -missing)
            return
        }
        // a busy server would refuse a new connection too, the refused parts go first
        val refused = working.filter { it.isRefusedByBusyServer }
        refused.take(freed).forEach { it.retryNow() }
        repeat(missing - refused.size) {
            val next = getNextPart() ?: return
            next.start()
        }
    }

    private fun reconnectSilentParts() {
        if (!canReconnect()) return
        val working = getPartDownloaders().filter { it.isWorking }
        val hasFreeConnection = working.size < getConnectionCount()
        working
            .filter { it.isSilentForTooLong() }
            .filter { hasFreeConnection || isSilentAlone(it, working) }
            .forEach { it.reconnect() }
    }

    /** When all the connections are silent, the network is cut: new connections would not work better. */
    private fun isSilentAlone(partDownloader: T, working: List<T>): Boolean {
        val silentSince = partDownloader.meter.silentSince() ?: return false
        return working.any {
            val lastReceivedAt = it.meter.lastReceivedAt
            lastReceivedAt != null && (lastReceivedAt - silentSince).nanoseconds >= OTHERS_STILL_RECEIVE
        }
    }

    private fun since(nanoTime: Long): Duration = (System.nanoTime() - nanoTime).nanoseconds

    private companion object {
        val WATCH_INTERVAL = 500.milliseconds
        val OTHERS_STILL_RECEIVE = 1.seconds
        val RECENT = 5.seconds
    }
}
