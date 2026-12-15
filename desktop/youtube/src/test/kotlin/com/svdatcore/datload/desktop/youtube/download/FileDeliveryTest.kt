package com.svdatcore.datload.desktop.youtube.download

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

class FileDeliveryTest : FunSpec({
    fun source(size: Int = 5) = tempdir().resolve("media.mp4").apply { writeBytes(ByteArray(size) { it.toByte() }) }
    fun File.names() = list().orEmpty().toList()
    val toAnotherDisk = FileDelivery(isSameDisk = { _, _ -> false })

    test("on the same disk the file is moved without being copied") {
        val source = source()
        val output = tempdir().resolve("video.mp4")
        FileDelivery(copy = { _, _ -> error("not expected") }).deliver(source, output, canReplace = false)
        output.length() shouldBe 5
        source.exists() shouldBe false
    }

    test("to another disk the file is copied whole") {
        val source = source(size = 3_000_000)
        val output = tempdir().resolve("video.mp4")
        toAnotherDisk.deliver(source, output, canReplace = false)
        output.readBytes().contentEquals(source.readBytes()) shouldBe true
        output.parentFile.names() shouldBe listOf("video.mp4")
    }

    listOf("same disk" to FileDelivery(), "another disk" to toAnotherDisk).forEach { (name, delivery) ->
        test("$name: a file is only replaced when that is allowed") {
            val source = source()
            val output = tempdir().resolve("video.mp4").apply { writeText("precious") }
            shouldThrow<IOException> { delivery.deliver(source, output, canReplace = false) }
            output.readText() shouldBe "precious"
            output.parentFile.names() shouldBe listOf("video.mp4")
            source.exists() shouldBe true

            delivery.deliver(source, output, canReplace = true)
            output.length() shouldBe 5
        }
    }

    test("an interrupted copy leaves nothing behind") {
        val half = CompletableDeferred<Unit>()
        val delivery = FileDelivery(isSameDisk = { _, _ -> false }, copy = { _, destination ->
            destination.writeText("half")
            half.complete(Unit)
            awaitCancellation()
        })
        val output = tempdir().resolve("video.mp4")
        coroutineScope {
            val job = launch { delivery.deliver(source(), output, canReplace = false) }
            half.await()
            output.parentFile.names() shouldBe listOf("video.mp4.datload")
            job.cancelAndJoin()
        }
        output.parentFile.names() shouldBe emptyList()
    }

    test("the copy stops when it is cancelled") {
        val copied = tempdir().resolve("copy.mp4")
        coroutineScope {
            launch {
                cancel()
                copyInPieces(source(), copied)
            }
        }
        copied.exists() shouldBe false
    }

    test("a disk that can't be identified is another one") {
        areOnSameDisk(tempdir(), tempdir()) shouldBe true
        areOnSameDisk(tempdir(), File(tempdir(), "missing")) shouldBe false
    }
})
