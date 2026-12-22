package com.svdatcore.core.downloader.destination

import okio.Buffer
import okio.FileHandle
import okio.ForwardingSink
import okio.Sink
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.channels.ClosedChannelException
import kotlin.math.min

/**
 * A file that all the connections of a download write at the same time.
 *
 * The handle of okio writes 8 KB at a time, and keeps every write waiting while the disk is flushed, which lasts for
 * seconds on a slow one. Here the data goes by large blocks, and the writes only wait for each other.
 */
internal class SharedFileHandle(file: File) : FileHandle(readWrite = true) {
    private val file = RandomAccessFile(file, "rw")

    // Windows keeps the writes waiting when they use the same access to the file as the flush
    private val flushedFile = try {
        RandomAccessFile(file, "rw")
    } catch (e: IOException) {
        this.file.close()
        throw e
    }
    private val flushLock = Any()
    private var isClosed = false

    /** Like okio's sinks, it can be used until it is closed, even when the handle is closed before it. */
    fun blockSink(fileOffset: Long): Sink = BlockSink(sink(fileOffset), fileOffset)

    @Synchronized
    override fun protectedRead(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int): Int {
        file.seek(fileOffset)
        var total = 0
        while (total < byteCount) {
            val count = file.read(array, arrayOffset + total, byteCount - total)
            if (count == -1) {
                return if (total == 0) -1 else total
            }
            total += count
        }
        return total
    }

    @Synchronized
    override fun protectedWrite(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int) {
        file.seek(fileOffset)
        file.write(array, arrayOffset, byteCount)
    }

    override fun protectedFlush() {
        synchronized(flushLock) {
            // its last user has just closed it: nothing says that the content is on the disk
            if (isClosed) throw ClosedChannelException()
            flushedFile.fd.sync()
        }
    }

    @Synchronized
    override fun protectedResize(size: Long) {
        file.setLength(size)
    }

    @Synchronized
    override fun protectedSize(): Long = file.length()

    override fun protectedClose() {
        synchronized(flushLock) {
            isClosed = true
            flushedFile.use {
                synchronized(this) {
                    file.close()
                }
            }
        }
    }

    /** [openStream] is only used to keep the file open. */
    private inner class BlockSink(
        openStream: Sink,
        private var position: Long,
    ) : ForwardingSink(openStream) {
        private var block = ByteArray(0)

        override fun write(source: Buffer, byteCount: Long) {
            var remaining = byteCount
            while (remaining > 0) {
                val size = min(remaining, MAX_BLOCK_SIZE).toInt()
                fillBlock(source, size)
                protectedWrite(position, block, 0, size)
                position += size
                remaining -= size
            }
        }

        private fun fillBlock(source: Buffer, size: Int) {
            if (block.size < size) {
                block = ByteArray(size)
            }
            var filled = 0
            while (filled < size) {
                val count = source.read(block, filled, size - filled)
                check(count != -1) { "the buffer is shorter than expected" }
                filled += count
            }
        }
    }

    private companion object {
        const val MAX_BLOCK_SIZE = 1024 * 1024L
    }
}
