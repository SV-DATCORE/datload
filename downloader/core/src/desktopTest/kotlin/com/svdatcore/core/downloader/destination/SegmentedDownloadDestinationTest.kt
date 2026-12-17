package com.svdatcore.core.downloader.destination

import com.svdatcore.core.downloader.part.MediaSegment
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import okio.Buffer
import java.io.File
import java.io.RandomAccessFile
import kotlin.concurrent.thread

class SegmentedDownloadDestinationTest : FunSpec({
    val folder = tempdir()

    // the other systems delete a file even if a program uses it
    val locksFiles = System.getProperty("os.name").startsWith("Windows")

    fun segments(count: Int) = (1L..count).map {
        MediaSegment(segmentIndex = it, link = "https://example.com/$it.ts", duration = 4.0)
    }

    fun destination(name: String, parts: List<MediaSegment>) = SegmentedDownloadDestination(
        tempDirectory = folder.resolve("parts-$name"),
        getFileName = { it.getID().toString() },
        getAllParts = { parts },
        appendMode = false,
        outputFile = folder.resolve(name),
    )

    fun SegmentedDownloadDestination.download(part: MediaSegment): DestWriter =
        getWriterFor(part).also { writer ->
            writer.use { it.write(Buffer().writeUtf8("<${part.getID()}>")) }
        }

    fun DestWriter.shouldBeClosed() {
        // okio refuses to work with a closed file
        shouldThrow<IllegalStateException> { writer.size() }
    }

    test("the file of a segment is closed when its download ends") {
        val (part) = segments(1)
        val destination = destination("closed.ts", listOf(part))
        val writer = destination.download(part)

        destination.onPartCancelled(part)

        writer.shouldBeClosed()
    }

    test("every file opened for a segment is closed when its download ends") {
        val (part) = segments(1)
        val destination = destination("reopened.ts", listOf(part))
        // a pause may go unnoticed, the segment is then opened a second time
        val writers = List(2) { destination.download(part) }

        destination.onPartCancelled(part)

        writers.forEach { it.shouldBeClosed() }
    }

    test("the segments are deleted once they are joined") {
        val parts = segments(12)
        val destination = destination("joined.ts", parts)
        parts.forEach {
            destination.download(it)
            destination.onPartCancelled(it)
        }

        destination.onAllPartsCompleted()

        destination.outputFile.readText() shouldBe parts.joinToString("") { "<${it.getID()}>" }
        destination.tempDirectory.exists() shouldBe false
    }

    test("the segments which are still open are closed then deleted") {
        val parts = segments(3)
        val destination = destination("open.ts", parts)
        val writers = parts.map { destination.download(it) }

        destination.cleanUpJunkFiles()

        writers.forEach { it.shouldBeClosed() }
        destination.tempDirectory.exists() shouldBe false
    }

    fun SegmentedDownloadDestination.downloadAndLockFirst(parts: List<MediaSegment>): RandomAccessFile {
        parts.forEach {
            download(it)
            onPartCancelled(it)
        }
        return RandomAccessFile(tempDirectory.resolve("1"), "r")
    }

    test("a segment locked by another program does not keep the other ones").config(enabled = locksFiles) {
        val parts = segments(3)
        val destination = destination("locked.ts", parts)

        destination.downloadAndLockFirst(parts).use {
            destination.cleanUpJunkFiles()
        }

        listOf("2", "3").map(destination.tempDirectory::resolve).filter(File::exists) shouldBe emptyList()
    }

    test("a segment locked for a short time is deleted too").config(enabled = locksFiles) {
        val parts = segments(3)
        val destination = destination("busy.ts", parts)
        val lock = destination.downloadAndLockFirst(parts)
        val unlocking = thread {
            Thread.sleep(150)
            lock.close()
        }

        destination.cleanUpJunkFiles()
        unlocking.join()

        destination.tempDirectory.exists() shouldBe false
    }
})
