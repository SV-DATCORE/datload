package com.svdatcore.datload.desktop.updater

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class RestartMomentTest : FunSpec({
    fun canRestart(windows: Int, busy: Boolean) =
        RestartMoment(openWindows = { windows }, isBusy = { busy }).canRestartUnseen()

    test("restarts only without any window and with nothing to do") {
        canRestart(windows = 0, busy = false) shouldBe true

        canRestart(windows = 1, busy = false) shouldBe false
        canRestart(windows = 0, busy = true) shouldBe false
        canRestart(windows = 1, busy = true) shouldBe false
    }
})
