package com.svdatcore.core.downloader.downloaditem.hls

import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import java.nio.ByteBuffer

private fun box(type: String, vararg contents: ByteArray): ByteArray {
    val size = 8 + contents.sumOf { it.size }
    return contents.fold(ByteBuffer.allocate(8).putInt(size).put(type.toByteArray()).array(), ByteArray::plus)
}

/** @param duration in thousandths of a second */
internal fun movieHeader(duration: Long, version: Int = 0): ByteArray {
    val content = ByteBuffer.allocate(40).putInt(version shl 24)
    if (version == 0) {
        content.putInt(1).putInt(1).putInt(1_000).putInt(duration.toInt())
    } else {
        content.putLong(1).putLong(1).putInt(1_000).putLong(duration)
    }
    return box("mvhd", content.array())
}

internal fun mp4(header: ByteArray, after: String = "segments"): ByteArray {
    return box("ftyp", "iso5".toByteArray()) + box("moov", box("udta"), header, box("mvex")) + after.toByteArray()
}

class Mp4DurationTest : FunSpec({
    val folder = tempdir()

    fun write(content: ByteArray, seconds: Double): ByteArray {
        val file = folder.resolve("film.mp4").apply { writeBytes(content) }
        writeMp4Duration(file, seconds)
        return file.readBytes()
    }

    context("the length of the film is written without touching anything else") {
        withData(0, 1) { version ->
            write(mp4(movieHeader(0, version)), 61.5) shouldBe mp4(movieHeader(61_500, version))
        }
    }

    test("an unknown length is replaced") {
        write(mp4(movieHeader(0xFFFFFFFF)), 61.5) shouldBe mp4(movieHeader(61_500))
    }

    test("a length that is already there is kept") {
        write(mp4(movieHeader(5_000)), 61.5) shouldBe mp4(movieHeader(5_000))
    }

    context("other files are left alone") {
        withData(
            mapOf(
                "empty" to ByteArray(0),
                "cut" to mp4(movieHeader(0)).copyOf(40),
                ".ts" to ByteArray(376) { if (it % 188 == 0) 0x47 else it.toByte() },
                "boxes without size" to ByteArray(64),
                "no movie header" to box("ftyp", ByteArray(4)) + box("moov", box("mvex")),
                "no time scale" to mp4(box("mvhd", ByteArray(40))),
                "unknown version" to mp4(movieHeader(0, version = 0).also { it[8] = 2 }),
            )
        ) { content ->
            write(content, 61.5) shouldBe content
        }
    }

    test("a length that does not fit is not written") {
        write(mp4(movieHeader(0)), 1e9) shouldBe mp4(movieHeader(0))
    }

    context("a length that is not a number is not written") {
        withData(Double.NaN, Double.POSITIVE_INFINITY) { seconds ->
            val film = mp4(movieHeader(0, version = 1))
            write(film, seconds) shouldBe film
        }
    }
})
