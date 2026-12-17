package com.svdatcore.core.downloader.part

import com.svdatcore.core.downloader.destination.DatloadFileHandle
import com.svdatcore.core.downloader.destination.DestWriter
import com.svdatcore.core.downloader.destination.SharedFileHandle
import com.svdatcore.core.downloader.exception.DestinationWriteException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import okio.Buffer
import okio.FileHandle
import java.io.File
import java.io.IOException

class BlockWriterTest : FunSpec({
    val folder = tempdir()
    var now = 0L
    val bytes = ByteArray(BlockWriter.BLOCK_SIZE.toInt()) { it.toByte() }

    fun writing(
        name: String,
        openFile: (File) -> FileHandle = ::SharedFileHandle,
        block: (writer: BlockWriter, written: List<Long>, file: File) -> Unit,
    ) {
        now = 0
        val file = folder.resolve(name).apply { createNewFile() }
        DatloadFileHandle(openFile(file)).use { handle ->
            DestWriter(0, file, 0, handle).use { destWriter ->
                val written = mutableListOf<Long>()
                block(BlockWriter(destWriter, clock = { now }) { written += it }, written, file)
            }
        }
    }

    test("small pieces are written together") {
        writing("together") { writer, written, file ->
            val source = Buffer().write(bytes)
            while (writer.receive(source, 8192) != -1L) {
                writer.writeIfNeeded()
            }

            written shouldContainExactly listOf(BlockWriter.BLOCK_SIZE)
            writer.pendingBytes shouldBe 0
            file.readBytes() shouldBe bytes
        }
    }

    test("the bytes which are not in the file are not announced") {
        writing("pending") { writer, written, file ->
            writer.receive(Buffer().write(bytes, 0, 100), 8192)
            writer.writeIfNeeded()

            written.shouldBeEmpty()
            writer.pendingBytes shouldBe 100
            file.length() shouldBe 0

            writer.write()

            written shouldContainExactly listOf(100)
            file.length() shouldBe 100
        }
    }

    test("the pieces of a slow connection don't wait for a whole block") {
        writing("slow") { writer, written, _ ->
            writer.receive(Buffer().write(bytes, 0, 10), 8192)
            now += BlockWriter.MAX_DELAY_NANOS
            writer.writeIfNeeded()

            written shouldContainExactly listOf(10)
        }
    }

    test("after an error of the disk, nothing is announced nor written at the wrong place") {
        writing("error", openFile = { FullDisk() }) { writer, written, _ ->
            writer.receive(Buffer().write(bytes, 0, 10), 8192)

            shouldThrow<DestinationWriteException> { writer.write() }
            writer.write()

            written.shouldBeEmpty()
            writer.pendingBytes shouldBe 0
        }
    }
})

private class FullDisk : FileHandle(readWrite = true) {
    override fun protectedRead(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int) = -1
    override fun protectedWrite(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int) {
        throw IOException("the disk is full")
    }

    override fun protectedFlush() = Unit
    override fun protectedResize(size: Long) = Unit
    override fun protectedSize() = 0L
    override fun protectedClose() = Unit
}
