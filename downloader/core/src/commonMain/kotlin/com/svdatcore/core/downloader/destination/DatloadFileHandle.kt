package com.svdatcore.core.downloader.destination

import okio.Buffer
import okio.Closeable
import okio.FileHandle
import okio.ForwardingSink
import okio.ForwardingSource
import okio.IOException
import okio.Sink
import okio.Source
import java.io.SyncFailedException
import java.nio.channels.ClosedChannelException

class DatloadFileHandle(
    val delegate: FileHandle,
) : Closeable {
    @Volatile
    var ruined = false
        private set

    private fun markRuined(throwable: Throwable) {
        ruined = true
    }

    /**
     * @return false when the file is already closed: what was written may not be on the disk yet
     */
    fun flushOrThrowIfRuined(): Boolean {
        try {
            if (ruined) {
                throw SyncFailedException("the sink ruined while writing")
            }
            delegate.flush()
            return true
        } catch (_: ClosedChannelException) {
            return false
        } catch (_: IllegalStateException) {
            // okio says it this way
            return false
        } catch (e: IOException) {
            e.printStackTrace()
            markRuined(e)
            throw e
        }
    }

    override fun close() {
        delegate.close()
    }

    fun size() = delegate.size()
    fun resize(size: Long) = delegate.resize(size)

    fun sink(offset: Long): Sink {
        return RuinAwareSink(
            when (delegate) {
                is SharedFileHandle -> delegate.blockSink(offset)
                else -> delegate.sink(fileOffset = offset)
            },
            ::markRuined
        )
    }

    fun source(offset: Long): Source {
        return RuinAwareSource(
            delegate.source(offset),
            ::markRuined
        )
    }

    private class RuinAwareSink(
        sink: Sink,
        private val onFail: (Throwable) -> Unit,
    ) : ForwardingSink(sink) {
        override fun write(source: Buffer, byteCount: Long) {
            try {
                super.write(source, byteCount)
            } catch (t: Throwable) {
                onFail(t)
                throw t
            }
        }
    }

    private class RuinAwareSource(
        source: Source,
        private val onFail: (Throwable) -> Unit,
    ) : ForwardingSource(source) {
        override fun read(sink: Buffer, byteCount: Long): Long {
            try {
                return super.read(sink, byteCount)
            } catch (t: Throwable) {
                onFail(t)
                throw t
            }
        }
    }
}
