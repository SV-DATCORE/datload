package com.svdatcore.core.downloader.part

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlin.random.Random

class PartSplitSupportTest : FunSpec({
    test("the two parts follow each other") {
        val part = RangedPart(0, 999_999)
        val newPart = PartSplitSupport(part).splitPart(keptShare = 0.25, minNewPartSize = 1).shouldNotBeNull()

        newPart.from shouldBe 250_000
        newPart.to shouldBe 999_999
        part.to shouldBe 249_999
    }

    test("what the connection has reserved stays in its part") {
        val part = RangedPart(0, 999_999)
        val support = PartSplitSupport(part)
        val reserved = support.howMuchCanRead(8192)

        val newPart = support.splitPart(keptShare = 0.0, minNewPartSize = 1).shouldNotBeNull()

        newPart.from shouldBe reserved
        support.remainingSafe() shouldBe reserved
    }

    test("a part which has reserved nothing yet keeps its beginning") {
        val part = RangedPart(1_000, 999_999)
        val support = PartSplitSupport(part)

        support.splitPart(keptShare = 0.0, minNewPartSize = 1) shouldBe null
        part.to shouldBe 999_999
    }

    test("a part is not cut when the new one would be too small") {
        val part = RangedPart(0, 999)
        val support = PartSplitSupport(part)

        support.splitPart(keptShare = 0.5, minNewPartSize = 501) shouldBe null
        part.to shouldBe 999
        PartSplitSupport(RangedPart(0, null)).splitPart(keptShare = 0.5, minNewPartSize = 1) shouldBe null
        PartSplitSupport(RangedPart(0, 999, current = 1_000)).splitPart(0.0, minNewPartSize = 0) shouldBe null
    }

    test("the reserve is small compared to what a connection receives in a second") {
        PartSplitSupport.SAFE_ZONE_SIZE shouldBeLessThan 64 * 1024L
    }

    test("every byte belongs to one part only, whatever the moments of the cuts") {
        val random = Random(1)
        repeat(200) {
            val part = RangedPart(0, random.nextLong(1, 2_000_000))
            val end = part.to.shouldNotBeNull()
            val support = PartSplitSupport(part)
            val newParts = mutableListOf<RangedPart>()
            while (!part.isCompleted) {
                part.current += support.howMuchCanRead(8192).coerceAtMost(random.nextLong(1, 8193))
                if (random.nextInt(20) == 0) {
                    support.splitPart(random.nextDouble(), minNewPartSize = 1)?.let(newParts::add)
                }
            }
            val ranges = (newParts + part).sortedBy { it.from }
            ranges.first().from shouldBe 0
            ranges.last().to shouldBe end
            ranges.zipWithNext().forEach { (first, second) -> second.from shouldBe first.to?.plus(1) }
        }
    }
})
