package com.svdatcore.core.downloader.utils

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldBeMonotonicallyIncreasing
import io.kotest.matchers.comparables.shouldBeLessThanOrEqualTo
import io.kotest.matchers.shouldBe
import java.io.File

class EmptyFileCreatorTest : FunSpec({
    val folder = tempdir()
    val length = 150 * 1024 * 1024L + 7

    fun creator(sparse: Boolean) = EmptyFileCreator(
        object : IDiskStat {
            override fun getRemainingSpace(path: File): Long = Long.MAX_VALUE
        },
        useSparseFile = { sparse },
    )

    test("a file filled with zeros has the right size, and its progress is not announced for nothing") {
        val file = folder.resolve("filled")
        val percents = mutableListOf<Int>()
        creator(sparse = false).prepareFile(file, length) { percent -> percent?.let(percents::add) }

        file.length() shouldBe length
        percents.shouldBeMonotonicallyIncreasing()
        percents.last() shouldBe 100
        percents.size shouldBeLessThanOrEqualTo 110
    }

    test("a sparse file has the right size") {
        val file = folder.resolve("sparse")
        creator(sparse = true).prepareFile(file, length) {}
        file.length() shouldBe length
    }

    test("a file which is too short is completed") {
        val file = folder.resolve("short").apply { writeBytes(ByteArray(10) { 1 }) }
        creator(sparse = false).prepareFile(file, 100) {}
        file.readBytes() shouldBe ByteArray(10) { 1 } + ByteArray(90)
    }
})
