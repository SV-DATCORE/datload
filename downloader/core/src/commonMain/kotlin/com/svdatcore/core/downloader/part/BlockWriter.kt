package com.svdatcore.core.downloader.part

import com.svdatcore.core.downloader.destination.DestWriter
import okio.Buffer
import okio.Source

/**
 * Gathers what a connection receives, to write it by large blocks instead of 8 KB at a time.
 *
 * [onWritten] is only called once the bytes are in the file: the state of a download must never count the others.
 */
internal class BlockWriter(
    private val destWriter: DestWriter,
    private val clock: () -> Long = System::nanoTime,
    private val onWritten: (byteCount: Long) -> Unit,
) {
    private val pending = Buffer()
    private var lastWriteAt = clock()

    val pendingBytes: Long
        get() = pending.size

    /** @return the number of bytes received, -1 at the end of the [source] */
    fun receive(source: Source, maxBytes: Long): Long = source.read(pending, maxBytes)

    fun writeIfNeeded() {
        if (pending.size >= BLOCK_SIZE || clock() - lastWriteAt >= MAX_DELAY_NANOS) {
            write()
        }
    }

    fun write() {
        val byteCount = pending.size
        if (byteCount > 0) {
            try {
                destWriter.write(pending, byteCount)
            } catch (e: Exception) {
                // what remains would be written at the wrong place
                pending.clear()
                throw e
            }
            onWritten(byteCount)
        }
        lastWriteAt = clock()
    }

    companion object {
        const val BLOCK_SIZE = 256 * 1024L

        // the progress must stay smooth on a slow connection
        const val MAX_DELAY_NANOS = 100_000_000L
    }
}
