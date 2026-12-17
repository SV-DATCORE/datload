package com.svdatcore.core.downloader.downloaditem

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeMonotonicallyIncreasing
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class RetryDelaysTest : FunSpec({
    test("a download starts again quickly after a short problem") {
        RetryDelays.after(0) shouldBe 3.seconds
        RetryDelays.after(1) shouldBe 3.seconds
    }

    test("the default number of tries is enough for a network which comes back after half a minute") {
        val waits = (0..3).map(RetryDelays::after)
        waits.shouldBeMonotonicallyIncreasing()
        waits.fold(Duration.ZERO, Duration::plus) shouldBeGreaterThan 40.seconds
    }

    test("the wait is never longer than a minute") {
        RetryDelays.after(1_000) shouldBe 60.seconds
        RetryDelays.after(-1) shouldBe 3.seconds
    }
})
