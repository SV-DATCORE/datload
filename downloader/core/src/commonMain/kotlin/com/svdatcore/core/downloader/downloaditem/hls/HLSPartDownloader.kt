package com.svdatcore.core.downloader.downloaditem.hls

import com.svdatcore.core.downloader.connection.Connection
import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import com.svdatcore.core.downloader.destination.DestWriter
import com.svdatcore.core.downloader.exception.ServerPartIsNotTheSameAsWeExpectException
import com.svdatcore.core.downloader.part.MediaSegment
import com.svdatcore.core.downloader.part.PartDownloader
import com.svdatcore.core.downloader.part.SegmentByteRange
import com.svdatcore.core.util.HttpUrlUtils
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import com.svdatcore.core.downloader.utils.speedlimiter.SpeedLimiter
import kotlin.coroutines.cancellation.CancellationException

class HLSPartDownloader(
    part: MediaSegment,
    getDestWriter: () -> DestWriter,
    private val credentials: IHLSCredentials,
    private val client: HttpDownloaderClient,
    private val speedLimiters: List<SpeedLimiter>,
    /** true for the first segment of a video saved as .ts */
    private val isTransportStreamStart: Boolean = false,
) : PartDownloader<
        MediaSegment
        >(
    part = part,
    getDestWriter = getDestWriter,
) {
    override fun howMuchCanRead(maxAllowed: Long, pendingBytes: Long): Long {
        return maxAllowed
    }

    override suspend fun connectAndVerify(): Connection<HttpResponseInfo> {
        val fullLink = part.link
            .takeIf { HttpUrlUtils.isValidUrl(it) }
            ?.let(HttpUrlUtils::createURL)
            ?: HttpUrlUtils.createURL(credentials.link).resolve(part.link)
        requireNotNull(fullLink) {
            "link is incorrect! ${part.link}"
        }
        val connect = client.connect(
            credentials.forPlaylistResource(fullLink),
            part.byteRange?.from, part.byteRange?.to,
        )
        if (stop || !currentCoroutineContext().isActive) {
            connect.close()
            throw CancellationException()
        }
        // a refused segment is an error: as a cancellation it would never be retried nor reported
        connect.responseInfo.unsuccessFullException?.let {
            connect.close()
            throw it
        }
        part.byteRange?.let { range ->
            if (!connect.responseInfo.isExactly(range)) {
                connect.close()
                throw ServerPartIsNotTheSameAsWeExpectException(
                    start = range.from,
                    end = range.to,
                    expectedLength = range.length,
                    actualLength = connect.responseInfo.contentLength,
                )
            }
        }
        part.length = connect.responseInfo.contentLength
        val verified = if (isTransportStreamStart) connect.expectTransportStream(fullLink) else connect
        return verified.let {
            it.copy(
                source = speedLimiters.fold(meter.measure(it.source)) { acc, thr ->
                    thr.source(acc)
                }
            )
        }

    }

    override fun onCanceled(e: Throwable) {
        if (!part.isCompleted) {
            // we should restart failed parts
            part.resetCurrent()
        }
        super.onCanceled(e)
    }

    override fun onFinish() {
        part.isCompleted = true
        super.onFinish()
    }
}

/** A server that ignores the requested piece sends the whole file, which would break the video. */
private fun HttpResponseInfo.isExactly(range: SegmentByteRange): Boolean {
    if (!isPartial) {
        return range.from == 0L && contentLength == range.length
    }
    val sentRange = contentRange?.range
    return when {
        sentRange != null -> sentRange == range.from..range.to
        else -> contentLength == range.length
    }
}
