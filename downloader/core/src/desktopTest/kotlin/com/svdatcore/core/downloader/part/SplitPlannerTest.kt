package com.svdatcore.core.downloader.part

import com.svdatcore.core.downloader.DownloadSettings
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.seconds

private const val MB = 1024 * 1024L
private const val MIN_PART_SIZE = DownloadSettings.DEFAULT_MIN_PART_SIZE

class SplitPlannerTest : FunSpec({
    fun plan(vararg candidates: SplitCandidate<String>, expectedSpeed: Long?) =
        SplitPlanner.plan(candidates.toList(), expectedSpeed, MIN_PART_SIZE)

    test("without any speed, the biggest part is cut in two halves") {
        val plans = plan(
            SplitCandidate("small", 4 * MB, null),
            SplitCandidate("big", 8 * MB, null),
            expectedSpeed = null,
        )
        plans.first() shouldBe SplitPlan("big", keptShare = 0.5, minNewPartSize = MIN_PART_SIZE)
    }

    test("the part which needs the longest time is helped first, even when it is smaller") {
        plan(
            SplitCandidate("big and fast", 8 * MB, 4 * MB),
            SplitCandidate("small and slow", 4 * MB, MB / 4),
            expectedSpeed = 4 * MB,
        ).map { it.owner } shouldContainExactly listOf("small and slow", "big and fast")
    }

    test("a slow connection leaves most of its part, a fast one leaves a half") {
        val (slow, fast) = plan(
            SplitCandidate("slow", 8 * MB, MB),
            SplitCandidate("fast", 8 * MB, 4 * MB),
            expectedSpeed = 3 * MB,
        )
        slow.keptShare shouldBe 0.25
        fast.keptShare shouldBe 0.5
    }

    test("a silent connection leaves everything") {
        plan(SplitCandidate("silent", 4 * MB, 0), expectedSpeed = MB).single().keptShare shouldBe 0.0
    }

    test("a short part is only cut when it would take a long time") {
        val (slow, fast) = plan(
            SplitCandidate("fast", MB / 2, 4 * MB),
            SplitCandidate("slow", MB / 2, 100 * 1024),
            expectedSpeed = 4 * MB,
        )
        slow.owner shouldBe "slow"
        slow.minNewPartSize shouldBeLessThan MB / 4
        slow.keptShare shouldBeLessThan 0.1
        fast.minNewPartSize shouldBe MIN_PART_SIZE
    }

    test("the minimum size chosen by the user is respected, even for a slow part") {
        SplitPlanner.plan(listOf(SplitCandidate("slow", 8 * MB, 100 * 1024)), expectedSpeed = 4 * MB, 2 * MB)
            .single().minNewPartSize shouldBe 2 * MB
    }

    test("a part which ends before the answer of a new connection is not cut") {
        val candidates = listOf(
            SplitCandidate("short", 2 * MB, MB),
            SplitCandidate("long", 8 * MB, MB),
            SplitCandidate("silent", MB / 2, 0),
        )
        SplitPlanner.plan(candidates, expectedSpeed = MB, MIN_PART_SIZE, answerTime = 3.seconds)
            .map { it.owner } shouldContainExactlyInAnyOrder listOf("long", "silent")
    }

    test("a part which is entirely reserved can't be shared") {
        plan(SplitCandidate("reserved", 0, 10), expectedSpeed = MB).shouldBeEmpty()
    }
})
