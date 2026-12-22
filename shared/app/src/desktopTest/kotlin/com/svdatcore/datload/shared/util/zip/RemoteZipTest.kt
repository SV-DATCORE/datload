package com.svdatcore.datload.shared.util.zip

import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import com.svdatcore.datload.shared.util.localDownloaderClient
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Headers.Companion.headersOf
import okio.Buffer
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

private class FileServer(private val file: ByteArray, private val isPartialAllowed: Boolean = true) :
    Dispatcher(), AutoCloseable {
    val sent = AtomicLong()
    private val server = MockWebServer().apply {
        dispatcher = this@FileServer
        start(InetAddress.getLoopbackAddress(), 0)
    }
    val credentials get() = HttpDownloadCredentials(link = "http://files.example:${server.port}/a.zip")

    override fun dispatch(request: RecordedRequest): MockResponse {
        val range = request.headers["Range"]?.removePrefix("bytes=")?.split('-')?.takeIf { isPartialAllowed }
            ?: return answer(200, file, "Accept-Ranges", "none")
        val start = range[0].toInt()
        val end = minOf(range[1].toInt(), file.size - 1)
        val part = file.copyOfRange(start, end + 1)
        return answer(206, part, "Content-Range", "bytes $start-$end/${file.size}")
    }

    private fun answer(code: Int, body: ByteArray, header: String, value: String): MockResponse {
        sent.addAndGet(body.size.toLong())
        return MockResponse.Builder().code(code).headers(headersOf(header, value)).body(Buffer().write(body)).build()
    }

    override fun close() = server.close()
}

private fun zip(comment: String = "", write: ZipOutputStream.() -> Unit): ByteArray {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use {
        it.setComment(comment)
        it.write()
    }
    return bytes.toByteArray()
}

private fun ZipOutputStream.file(path: String, content: ByteArray = byteArrayOf()) {
    putNextEntry(ZipEntry(path))
    write(content)
    closeEntry()
}

class RemoteZipTest : FunSpec({
    suspend fun FileServer.list() = withTimeout(30.seconds) { RemoteZip(localDownloaderClient()).list(credentials) }
    suspend fun FileServer.failure() = shouldThrow<ZipException> { list() }.failure

    test("lists the files without receiving them") {
        val movie = Random(1).nextBytes(3_000_000)
        val file = zip(comment = "with a comment") {
            putNextEntry(ZipEntry("été/"))
            file("été/film.mp4", movie)
            file("notes.txt", "hello".toByteArray())
        }
        FileServer(file).use { server ->
            val items = server.list()
            items.map { it.path } shouldBe listOf("été/", "été/film.mp4", "notes.txt")
            items.map { it.size } shouldBe listOf(0L, 3_000_000L, 5L)
            items.map { it.isFolder } shouldBe listOf(true, false, false)
            items.none { it.isEncrypted } shouldBe true
            server.sent.get() shouldBeLessThan 100_000L
        }
    }

    test("a program can be before the files") {
        val file = Random(2).nextBytes(200_000) + zip { file("setup.ini", "a".toByteArray()) }
        FileServer(file).use { it.list().map { item -> item.path } shouldBe listOf("setup.ini") }
    }

    test("more files than the old format can count") {
        val file = zip { repeat(70_000) { file("$it") } }
        FileServer(file).use { it.list().size shouldBe 70_000 }
    }

    test("an empty file is not a mistake") {
        FileServer(zip { }).use { it.list() shouldBe emptyList() }
    }

    test("says why it is not possible") {
        FileServer(zip { file("a") }, isPartialAllowed = false).use { it.failure() shouldBe ZipFailure.NO_PARTIAL_DOWNLOAD }
        FileServer(Random(3).nextBytes(500_000)).use { it.failure() shouldBe ZipFailure.NOT_A_ZIP }
        FileServer("tiny".toByteArray()).use { it.failure() shouldBe ZipFailure.NOT_A_ZIP }
    }
})

class ZipDirectoryTest : FunSpec({
    fun directoryOf(file: ByteArray): ByteArray {
        val place = ZipDirectory.find(file, file.size.toLong())!!
        return file.copyOfRange(place.start.toInt(), (place.start + place.size).toInt())
    }

    test("a cut list is refused") {
        val directory = directoryOf(zip { file("first.txt"); file("second.txt") })
        ZipDirectory.read(directory)!!.size shouldBe 2
        ZipDirectory.read(directory.copyOf(60)) shouldBe null
        ZipDirectory.read(byteArrayOf(1, 2, 3)) shouldBe null
    }

    test("the sizes over 4 GB are in another place") {
        val directory = directoryOf(zip { file("big.iso") })
        val nameEnd = 46 + "big.iso".length
        // both sizes say "look at the ZIP64 values", which are 5 GB and 4.5 GB
        repeat(8) { directory[20 + it] = -1 }
        directory[30] = 20
        val values = Buffer().writeShortLe(1).writeShortLe(16).writeLongLe(5_000_000_000).writeLongLe(4_500_000_000)
        val item = ZipDirectory.read(directory.copyOf(nameEnd) + values.readByteArray())!!.single()
        item.size shouldBe 5_000_000_000
        item.packedSize shouldBe 4_500_000_000
    }

    test("the names of the old programs") {
        val directory = directoryOf(zip { file("e.txt") })
        directory[8] = 1
        directory[9] = 0
        directory[46] = 0x82.toByte()
        val item = ZipDirectory.read(directory)!!.single()
        item.path shouldBe "é.txt"
        item.isEncrypted shouldBe true
    }

    test("only the formats made with ZIP") {
        listOf("a.zip", "b.CBZ", "app.apk").all(RemoteZip::isZipName) shouldBe true
        listOf("zip", "a.rar", "a.zip.part", "").none(RemoteZip::isZipName) shouldBe true
    }
})
