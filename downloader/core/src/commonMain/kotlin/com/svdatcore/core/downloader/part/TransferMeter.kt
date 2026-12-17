package com.svdatcore.core.downloader.part

import okio.Buffer
import okio.ForwardingSource
import okio.Source
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds

/**
 * Follows what a connection receives, to know its speed and since when it is silent.
 * It is written by the thread of the connection, and read by the others.
 */
internal class TransferMeter(
    private val clock: () -> Long = System::nanoTime,
) {
    private var connectedAt = 0L
    private var totalBytes = 0L
    private var windowStartedAt = 0L
    private var windowBytes = 0L
    private var lastSpeed: Long? = null
    private var waitingSince: Long? = null
    private var isOpen = false

    /** how long the server has needed at most to send something, it says what is normal for it */
    @get:Synchronized
    var longestWait: Duration = Duration.ZERO
        private set

    /** how long the server took to answer the last request */
    @get:Synchronized
    var answerTime: Duration? = null
        private set

    @get:Synchronized
    var lastReceivedAt: Long? = null
        private set

    /** [networkSource] must be the one of the network: a speed limiter also makes a connection wait. */
    fun measure(networkSource: Source): Source {
        onConnected()
        return object : ForwardingSource(networkSource) {
            override fun read(sink: Buffer, byteCount: Long): Long {
                onWaiting()
                return super.read(sink, byteCount).also(::onReceived)
            }
        }
    }

    /** The server may also be silent before its answer. */
    @Synchronized
    fun onRequestSent() {
        waitingSince = clock()
    }

    @Synchronized
    private fun onConnected() {
        val now = clock()
        waitingSince?.let { answerTime = (now - it).nanoseconds }
        rememberWait(now)
        connectedAt = now
        windowStartedAt = now
        windowBytes = 0
        totalBytes = 0
        lastSpeed = null
        lastReceivedAt = null
        waitingSince = null
        isOpen = true
    }

    @Synchronized
    private fun onWaiting() {
        waitingSince = clock()
    }

    @Synchronized
    private fun onReceived(byteCount: Long) {
        val now = clock()
        if (byteCount > 0) rememberWait(now)
        waitingSince = null
        if (byteCount <= 0) return
        lastReceivedAt = now
        totalBytes += byteCount
        windowBytes += byteCount
        if (now - windowStartedAt >= WINDOW_NANOS) {
            lastSpeed = speedOf(windowBytes, now - windowStartedAt)
            windowStartedAt = now
            windowBytes = 0
        }
    }

    private fun rememberWait(now: Long) {
        val waitedSince = waitingSince ?: return
        longestWait = maxOf(longestWait, (now - waitedSince).nanoseconds)
    }

    @Synchronized
    fun onClosed() {
        isOpen = false
        waitingSince = null
    }

    /** null while the speed is unknown, the mean speed once the connection is closed */
    @Synchronized
    fun bytesPerSecond(): Long? {
        if (!isOpen) {
            val end = lastReceivedAt ?: return null
            return speedOf(totalBytes, (end - connectedAt).coerceAtLeast(1))
        }
        val elapsed = clock() - windowStartedAt
        return when {
            elapsed >= WINDOW_NANOS -> speedOf(windowBytes, elapsed)
            else -> lastSpeed
        }
    }

    /** the moment since which the connection waits for the network, null when it does not wait for it */
    @Synchronized
    fun silentSince(): Long? = waitingSince

    fun silence(): Duration? = silentSince()?.let { (clock() - it).nanoseconds }

    private fun speedOf(bytes: Long, nanos: Long): Long =
        (bytes * NANOS_PER_SECOND / nanos).toLong()

    private companion object {
        const val WINDOW_NANOS = 300_000_000L
        const val NANOS_PER_SECOND = 1e9
    }
}
