package com.svdatcore.core.downloader.destination

import com.svdatcore.core.downloader.part.RangedPart
import com.svdatcore.core.downloader.utils.EmptyFileCreator
import com.svdatcore.core.downloader.utils.IDiskStat
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import okio.Buffer
import java.io.File
import kotlin.concurrent.thread

class SimpleDownloadDestinationTest : FunSpec({
    val folder = tempdir()
    val emptyFileCreator = EmptyFileCreator(
        object : IDiskStat {
            override fun getRemainingSpace(path: File): Long = Long.MAX_VALUE
        },
        useSparseFile = { true },
    )

    test("the incomplete file gets its final name even if a connection still has to release it") {
        val file = folder.resolve("film.mp4")
        val destination = SimpleDownloadDestination(
            file,
            appendExtensionToIncompleteDownloads = true,
            downloadId = 1,
            emptyFileCreator = emptyFileCreator,
        )
        val part = RangedPart(0, 3)
        destination.getWriterFor(part).use { it.write(Buffer().writeUtf8("film")) }

        // Windows does not rename an open file
        val lastConnection = thread {
            Thread.sleep(300)
            destination.onPartCancelled(part)
        }
        destination.onAllPartsCompleted()
        lastConnection.join()

        file.readText() shouldBe "film"
        folder.list().orEmpty().toList() shouldBe listOf("film.mp4")
    }
})
