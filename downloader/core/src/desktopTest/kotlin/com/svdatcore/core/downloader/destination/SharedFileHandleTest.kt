package com.svdatcore.core.downloader.destination

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import okio.Buffer
import okio.buffer
import okio.use
import kotlin.concurrent.thread
import kotlin.random.Random

class SharedFileHandleTest : FunSpec({
    val folder = tempdir()

    test("several connections write the same file, even during a flush") {
        val content = Random(1).nextBytes(8 * 1024 * 1024 + 123)
        val file = folder.resolve("shared")
        SharedFileHandle(file).use { handle ->
            val partSize = content.size / 8 + 1
            val writers = List(8) { index ->
                thread {
                    val from = index * partSize
                    val to = minOf(from + partSize, content.size)
                    handle.blockSink(from.toLong()).use { sink ->
                        for (start in from until to step 100_000) {
                            val size = minOf(100_000, to - start)
                            sink.write(Buffer().write(content, start, size), size.toLong())
                        }
                    }
                }
            }
            while (writers.any { it.isAlive }) {
                handle.flush()
            }
        }
        file.readBytes().contentEquals(content) shouldBe true
    }

    test("a block larger than the buffer is written entirely") {
        val content = Random(2).nextBytes(3 * 1024 * 1024 + 1)
        val file = folder.resolve("large")
        SharedFileHandle(file).use { handle ->
            handle.blockSink(0).use { it.write(Buffer().write(content), content.size.toLong()) }
            handle.size() shouldBe content.size
            handle.source(0).buffer().use { it.readByteArray() }.contentEquals(content) shouldBe true
        }
    }

    test("a connection can end its write after the file is closed, but a new one is refused") {
        val file = folder.resolve("closed")
        val handle = SharedFileHandle(file)
        val sink = handle.blockSink(0)
        handle.close()
        sink.write(Buffer().writeUtf8("end"), 3)
        sink.close()

        file.readText() shouldBe "end"
        shouldThrow<IllegalStateException> { handle.blockSink(0) }
        // Windows does not delete an open file
        file.delete() shouldBe true
    }
})
