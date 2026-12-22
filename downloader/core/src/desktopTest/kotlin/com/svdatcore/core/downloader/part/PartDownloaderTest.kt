package com.svdatcore.core.downloader.part

import com.svdatcore.core.downloader.connection.Connection
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.awaitCancellation

class PartDownloaderTest : FunSpec({
    class NeverAnswers : PartDownloader<RangedPart>(
        part = RangedPart(0, 99),
        getDestWriter = { error("nothing is written in these tests") },
    ) {
        override fun howMuchCanRead(maxAllowed: Long, pendingBytes: Long) = maxAllowed
        override suspend fun connectAndVerify(): Connection<*> = awaitCancellation()
    }

    test("a part which is stopped as soon as it starts can be started again") {
        repeat(500) { round ->
            val downloader = NeverAnswers()
            downloader.start()
            downloader.stop()
            downloader.join()
            withClue("start $round") { downloader.active shouldBe false }
        }
    }
})
