package com.svdatcore.core.downloader.connection

import okio.Source
import java.io.Closeable

data class Connection<out TResponseInfo : IResponseInfo>(
    val source: Source,
    val contentLength: Long,
    val responseInfo: TResponseInfo,
    /**
     * Gives up the rest of the content at once. Unlike [close], any thread can call it, even during a read.
     */
    val abort: () -> Unit = {},
) : Closeable {
    override fun close() {
        source.close()
    }
}
