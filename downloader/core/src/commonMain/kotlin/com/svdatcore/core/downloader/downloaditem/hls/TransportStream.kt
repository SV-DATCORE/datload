package com.svdatcore.core.downloader.downloaditem.hls

import com.svdatcore.core.downloader.connection.Connection
import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import com.svdatcore.core.downloader.exception.DownloadValidationException
import com.svdatcore.core.downloader.exception.FileChangedException
import com.svdatcore.core.downloader.part.MediaSegment
import com.svdatcore.core.downloader.utils.FileNameUtil
import com.svdatcore.core.util.HttpUrlUtils
import okhttp3.HttpUrl
import okio.Buffer
import okio.ForwardingSource
import okio.Source

/** Each packet of an MPEG-TS stream starts with this byte. */
private const val SYNC_BYTE: Byte = 0x47

internal fun segmentExtensionOf(link: HttpUrl): String? {
    return HttpUrlUtils.extractNameFromLink(link.toString())
        ?.let(FileNameUtil::getExtensionOrNull)
        ?.lowercase()
}

/** Null for an fMP4 stream: it starts with its initialization segment, which lasts no time. */
internal fun List<MediaSegment>.transportStreamStart(): MediaSegment? = firstOrNull()?.takeIf { it.duration > 0 }

/**
 * An address without extension does not say what is received, and some servers answer with a page which explains an
 * error: it would be saved as a video.
 */
internal fun Connection<HttpResponseInfo>.expectTransportStream(link: HttpUrl): Connection<HttpResponseInfo> {
    val isWebPage = responseInfo.isWebPage
    val isNamedTs = segmentExtensionOf(link) == "ts"
    if (isNamedTs && !isWebPage) return this
    if (isWebPage && !isNamedTs) {
        close()
        throw FileChangedException.GotAWebPage()
    }
    // a .ts file may be sent with the type of a web page, only its content is reliable
    return copy(
        source = TransportStreamSource(source) {
            if (isWebPage) FileChangedException.GotAWebPage() else NotTransportStreamException()
        }
    )
}

/** The first byte is checked during the download: waiting for it before would delay a pause. */
private class TransportStreamSource(
    source: Source,
    private val createError: () -> Exception,
) : ForwardingSource(source) {
    private var isChecked = false

    override fun read(sink: Buffer, byteCount: Long): Long {
        if (isChecked) return super.read(sink, byteCount)
        val start = Buffer()
        val readCount = super.read(start, byteCount)
        if (readCount == -1L || start[0] != SYNC_BYTE) throw createError()
        isChecked = true
        sink.write(start, readCount)
        return readCount
    }
}

class NotTransportStreamException : DownloadValidationException("the first segment of the video is not MPEG-TS") {
    override fun isCritical(): Boolean = true
}
