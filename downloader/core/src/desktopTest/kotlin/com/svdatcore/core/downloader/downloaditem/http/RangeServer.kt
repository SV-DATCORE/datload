package com.svdatcore.core.downloader.downloaditem.http

import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import okio.Buffer
import java.util.Collections
import java.util.concurrent.TimeUnit
import kotlin.time.Duration

/**
 * @param change what the server does with the requests of the parts. The first request, which only asks for the size
 * of the file, is not given to it.
 */
internal class RangeServer(
    private val content: ByteArray,
    private val acceptsRanges: Boolean = true,
    /** the time the server takes to prepare each answer, the first one included */
    private val answerDelay: Duration = Duration.ZERO,
    private val change: (index: Int, range: LongRange, response: MockResponse.Builder) -> MockResponse.Builder =
        { _, _, response -> response },
) : Dispatcher() {
    /** the parts which were asked, in order */
    val ranges: MutableList<LongRange> = Collections.synchronizedList(mutableListOf())

    override fun dispatch(request: RecordedRequest): MockResponse {
        val header = request.headers["range"]
        if (header == null || !acceptsRanges) {
            return MockResponse.Builder().body(Buffer().write(content)).build()
        }
        val (from, to) = header.removePrefix("bytes=").split("-")
        val range = from.toLong()..(to.toLongOrNull() ?: content.lastIndex.toLong())
            .coerceAtMost(content.lastIndex.toLong())
        val response = MockResponse.Builder().code(206)
            .body(Buffer().write(content, range.first.toInt(), (range.last - range.first + 1).toInt()))
            .setHeader("Content-Range", "bytes ${range.first}-${range.last}/${content.size}")
            .headersDelay(answerDelay.inWholeMilliseconds, TimeUnit.MILLISECONDS)
        if (range.first == 0L && range.last < PROBE_SIZE) return response.build()
        val index = synchronized(ranges) {
            ranges += range
            ranges.lastIndex
        }
        return change(index, range, response).build()
    }

    companion object {
        private const val PROBE_SIZE = 1024
    }
}
