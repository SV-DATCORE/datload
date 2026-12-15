package com.svdatcore.datload.shared.downloaderinui

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly

class DownloadSizeTotalsTest : FunSpec({
    test("every size is counted once") {
        listOf(DownloadSize.Bytes(300), DownloadSize.Bytes(1000)).totals()
            .shouldContainExactly(DownloadSize.Bytes(1300))
        listOf(DownloadSize.Bytes(300)).totals().shouldContainExactly(DownloadSize.Bytes(300))
    }

    test("durations have their own total") {
        listOf(DownloadSize.Bytes(300), DownloadSize.Duration(19.0), DownloadSize.Duration(1.0)).totals()
            .shouldContainExactly(DownloadSize.Bytes(300), DownloadSize.Duration(20.0))
    }

    test("nothing selected, nothing to count") {
        emptyList<DownloadSize>().totals().shouldBeEmpty()
    }
})
