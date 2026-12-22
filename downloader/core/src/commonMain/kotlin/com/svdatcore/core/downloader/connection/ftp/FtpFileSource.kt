package com.svdatcore.core.downloader.connection.ftp

import okio.Buffer
import okio.ForwardingSource
import okio.source
import java.io.InputStream

/**
 * What a session receives.
 *
 * @param limit FTP has no way to ask for the beginning of a file only, the rest is given up
 */
internal class FtpFileSource(
    input: InputStream,
    private val session: FtpSession,
    limit: Long?,
) : ForwardingSource(input.source()) {
    private var remaining = limit
    private var isExhausted = false

    override fun read(sink: Buffer, byteCount: Long): Long {
        val allowed = remaining?.coerceAtMost(byteCount) ?: byteCount
        if (isExhausted || (allowed == 0L && byteCount > 0L)) return -1
        val received = super.read(sink, allowed)
        if (received == -1L) {
            isExhausted = true
            session.expectCompleteTransfer()
        } else {
            remaining = remaining?.minus(received)
        }
        return received
    }

    override fun close() {
        // closing only the data would wait for the end of a file that nobody reads
        session.abort()
        super.close()
    }
}
