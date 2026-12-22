package com.svdatcore.core.downloader.destination

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import okio.Buffer

class DatloadFileHandleTest : FunSpec({
    val folder = tempdir()

    test("a file which is already closed is not said to be saved") {
        val handle = DatloadFileHandle(SharedFileHandle(folder.resolve("film.mp4")))
        handle.sink(0).use { it.write(Buffer().writeUtf8("film"), 4) }
        handle.flushOrThrowIfRuined() shouldBe true
        handle.close()
        handle.flushOrThrowIfRuined() shouldBe false
        handle.ruined shouldBe false
    }
})
