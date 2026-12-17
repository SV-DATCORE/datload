package com.svdatcore.core.downloader.part

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class UsualSilenceTest : FunSpec({
    test("a server which answers quickly is not waited for longer") {
        val usualSilence = UsualSilence()
        usualSilence.onLongestWait(40.milliseconds)
        usualSilence.limit shouldBe MIN_SILENCE_LIMIT
    }

    test("the habit of a slow server is kept for the next parts") {
        val usualSilence = UsualSilence()
        repeat(3) { usualSilence.onLongestWait(4.seconds) }
        usualSilence.limit shouldBe 8.seconds
    }

    test("a part which was not downloaded teaches nothing") {
        val usualSilence = UsualSilence()
        usualSilence.onLongestWait(8.seconds)
        repeat(3) { usualSilence.onLongestWait(Duration.ZERO) }
        usualSilence.limit shouldBe 16.seconds
    }

    test("a problem of the network is forgotten, and a dead connection is always replaced") {
        val usualSilence = UsualSilence()
        usualSilence.onLongestWait(50.seconds)
        usualSilence.limit shouldBe 30.seconds

        repeat(4) { usualSilence.onLongestWait(40.milliseconds) }
        usualSilence.limit shouldBe MIN_SILENCE_LIMIT
    }
})
