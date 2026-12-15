package com.svdatcore.datload.desktop.youtube.metadata

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class MediaHostProbeTest : FunSpec({
    test("a server is asked again only after a while") {
        var time = 0L
        val asked = mutableListOf<String>()
        val probe = MediaHostProbe(canConnect = { asked += it; it == "up" }, now = { time })
        repeat(2) {
            probe("up") shouldBe true
            probe("down") shouldBe false
        }
        asked shouldBe listOf("up", "down")
        time = MediaHostProbe.LIFETIME_MILLIS
        probe("down") shouldBe false
        asked shouldBe listOf("up", "down", "down")
    }

    test("a name that does not exist is not reachable") {
        MediaHostProbe()("nothing.invalid") shouldBe false
    }
})
