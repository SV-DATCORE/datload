package com.svdatcore.core.downloader.part

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import okio.Buffer
import okio.ForwardingSource
import kotlin.time.Duration.Companion.seconds

class TransferMeterTest : FunSpec({
    fun seconds(value: Double) = (value * 1e9).toLong()

    test("the speed is unknown until enough time has passed") {
        var now = 0L
        val meter = TransferMeter { now }
        meter.bytesPerSecond() shouldBe null

        val source = meter.measure(Buffer().write(ByteArray(10_000)))
        source.read(Buffer(), 1_000)
        meter.bytesPerSecond() shouldBe null

        now = seconds(0.5)
        source.read(Buffer(), 1_000)
        meter.bytesPerSecond() shouldBe 4_000
    }

    test("the speed follows the last moments") {
        var now = 0L
        val meter = TransferMeter { now }
        val source = meter.measure(Buffer().write(ByteArray(100_000)))
        now = seconds(1.0)
        source.read(Buffer(), 8_000)
        meter.bytesPerSecond() shouldBe 8_000

        now = seconds(2.0)
        source.read(Buffer(), 1_000)
        meter.bytesPerSecond() shouldBe 1_000

        // nothing comes anymore
        now = seconds(3.0)
        meter.bytesPerSecond() shouldBe 0
    }

    test("a closed connection keeps its mean speed") {
        var now = 0L
        val meter = TransferMeter { now }
        val source = meter.measure(Buffer().write(ByteArray(100_000)))
        now = seconds(1.0)
        source.read(Buffer(), 3_000)
        now = seconds(2.0)
        source.read(Buffer(), 1_000)
        meter.onClosed()

        now = seconds(60.0)
        meter.bytesPerSecond() shouldBe 2_000
        meter.silence() shouldBe null
    }

    test("a connection is only silent while it waits for the network") {
        var now = 0L
        val meter = TransferMeter { now }
        var silenceDuringRead = meter.silence()
        val network = object : ForwardingSource(Buffer().write(ByteArray(10))) {
            override fun read(sink: Buffer, byteCount: Long): Long {
                now += seconds(4.0)
                silenceDuringRead = meter.silence()
                return super.read(sink, byteCount)
            }
        }
        meter.measure(network).read(Buffer(), 10)

        silenceDuringRead shouldBe 4.seconds
        meter.longestWait shouldBe 4.seconds
        // for example during a long write on the disk
        now += seconds(10.0)
        meter.silence() shouldBe null
    }

    test("the wait for the answer of the server is a silence too") {
        var now = 0L
        val meter = TransferMeter { now }
        meter.onRequestSent()
        now = seconds(5.0)
        meter.silence() shouldBe 5.seconds

        meter.measure(Buffer())
        meter.silence() shouldBe null
        meter.longestWait shouldBe 5.seconds
    }
})
