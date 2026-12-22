package com.svdatcore.datload.shared.util.quota

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

private const val HOUR = 3_600_000L

class DataQuotaTest : FunSpec({
    val quota = DataQuota(isEnabled = true, maxBytes = 1000, periodHours = 5)

    test("the period begins with the first byte") {
        quota.receive(0, now = 10).periodStart.shouldBeNull()
        val used = quota.receive(400, now = 10).receive(500, now = 20)
        used.periodStart shouldBe 10
        used.periodEnd shouldBe 10 + 5 * HOUR
        used.receivedBytes shouldBe 900
        used.isReached(now = 30) shouldBe false
        used.receive(100, now = 40).isReached(now = 50) shouldBe true
    }

    test("the count starts again after the period") {
        val used = quota.receive(1000, now = 10)
        used.isReached(now = 9 + 5 * HOUR) shouldBe true
        used.isReached(now = 10 + 5 * HOUR) shouldBe false
        used.receive(300, now = 6 * HOUR).run {
            receivedBytes shouldBe 300
            periodStart shouldBe 6 * HOUR
        }
    }

    test("a clock which goes back does not block the downloads for years") {
        quota.receive(1000, now = 100 * HOUR).isReached(now = 50 * HOUR) shouldBe false
    }

    test("nothing is stopped without the quota") {
        quota.copy(isEnabled = false).receive(5000, now = 10).isReached(now = 20) shouldBe false
    }
})

class ReceivedBytesCounterTest : FunSpec({
    test("what was received before is not counted") {
        val counter = ReceivedBytesCounter()
        counter.onSizes(mapOf(1L to 500L))
        counter.take() shouldBe 0
        counter.onSizes(mapOf(1L to 800L))
        counter.take() shouldBe 300
        counter.take() shouldBe 0
    }

    test("a file which starts again is counted again") {
        val counter = ReceivedBytesCounter()
        counter.onSizes(mapOf(1L to 500L))
        counter.onSizes(mapOf(1L to 0L))
        counter.onSizes(mapOf(1L to 200L))
        counter.take() shouldBe 200
    }

    test("a file which is received between two checks is counted") {
        val counter = ReceivedBytesCounter()
        counter.onStarting(1, size = 0)
        counter.onCompleted(1, size = 700)
        counter.take() shouldBe 700
        // it is only counted once, even if its size is seen after its end
        counter.onSizes(mapOf(1L to 700L))
        counter.take() shouldBe 0
    }

    test("a file without a known size does not reduce the count") {
        val counter = ReceivedBytesCounter()
        counter.onSizes(mapOf(1L to 100L))
        counter.onCompleted(1, size = -1)
        counter.take() shouldBe 0
    }
})
