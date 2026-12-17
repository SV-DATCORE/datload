package com.svdatcore.core.downloader.utils.speedlimiter

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.comparables.shouldBeLessThan
import okio.Buffer
import okio.ForwardingSource
import okio.Source
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class OkioCustomizedThrottlerTest : FunSpec({
    /** as with an encrypted connection: each read gives a small record */
    class SmallRecords(source: Source) : ForwardingSource(source) {
        override fun read(sink: Buffer, byteCount: Long) = super.read(sink, minOf(byteCount, 1_000))
    }

    fun timeToRead(byteCount: Int, source: (Source) -> Source): Duration {
        val limited = OkioCustomizedThrottler()
            .apply { bytesPerSecond(2_000_000) }
            .source(source(Buffer().write(ByteArray(byteCount))))
        val sink = Buffer()
        return measureTime {
            while (limited.read(sink, 8_192) != -1L) sink.clear()
        }
    }

    // the first 256 KB are given at once, the rest needs a bit less than one second
    test("the limit is reached even when a connection gives less than asked") {
        timeToRead(2_000_000, ::SmallRecords) shouldBeLessThan 2.seconds
    }

    test("the limit is never exceeded") {
        timeToRead(2_000_000, ::SmallRecords) shouldBeGreaterThan 800.milliseconds
        timeToRead(2_000_000) { it } shouldBeGreaterThan 800.milliseconds
    }
})
