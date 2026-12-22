package com.svdatcore.datload.shared.torrent.metadata

import com.svdatcore.datload.shared.torrent.MAGNET
import com.svdatcore.datload.shared.torrent.TestFolders
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import com.svdatcore.datload.shared.torrent.download.FakeTorrentEngine
import com.svdatcore.datload.shared.torrent.testWebClient
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer

class TorrentSourceTest : FunSpec({
    val website = MockWebServer()
    val folders = TestFolders()
    beforeSpec { website.start() }
    afterSpec {
        website.close()
        folders.deleteAll()
    }
    val engine = FakeTorrentEngine()
    fun source() = TorrentSource(engine, TorrentFileClient(lazy { testWebClient() }))
    suspend fun failureOf(link: String) = shouldThrow<TorrentException> { source().load(link) }.failure

    test("a magnet link is only searched once") {
        val source = source()
        source.take(MAGNET) shouldBe null
        source.load(MAGNET) shouldBe engine.torrent
        source.load(MAGNET) shouldBe engine.torrent
        repeat(2) { source.take(MAGNET) shouldBe engine.torrent }
        engine.fetched.toList() shouldBe listOf(MAGNET)
    }

    test("the website receives what the browser sent, but gives the whole file") {
        website.enqueue(MockResponse.Builder().body("content").build())
        val link = website.url("/a.torrent").toString()
        val torrent = source().load(link, mapOf("Cookie" to "user=1", "Range" to "bytes=10-", "Host" to "elsewhere"))
        torrent.content.decodeToString() shouldBe "content"
        val request = website.takeRequest()
        request.headers["Cookie"] shouldBe "user=1"
        request.headers["Range"] shouldBe null
        request.headers["Host"] shouldBe "${website.hostName}:${website.port}"
    }

    test("says when the website refuses or does not answer") {
        website.enqueue(MockResponse.Builder().code(403).build())
        failureOf(website.url("/refused.torrent").toString()) shouldBe TorrentFailure.TORRENT_FILE_UNREACHABLE
        failureOf("http://127.0.0.1:1/a.torrent") shouldBe TorrentFailure.TORRENT_FILE_UNREACHABLE
    }

    test("a website can't fill the memory") {
        val large = Buffer().write(ByteArray(TorrentSource.MAX_TORRENT_FILE_SIZE.toInt() + 1))
        website.enqueue(MockResponse.Builder().chunkedBody(large, 1024 * 1024).build())
        failureOf(website.url("/large.torrent").toString()) shouldBe TorrentFailure.INVALID_TORRENT
    }

    test("reads the files of this computer") {
        val folder = folders.create()
        val file = folder.resolve("a.torrent").apply { writeText("local") }
        source().load(file.path).content.decodeToString() shouldBe "local"
        failureOf(folder.resolve("missing.torrent").path) shouldBe TorrentFailure.INVALID_TORRENT
    }

    test("a file that was replaced since the last download is read again") {
        val source = source()
        val file = folders.create().resolve("latest.torrent").apply { writeText("first") }
        source.load(file.path)
        // for the download that the window adds, not for the next one
        source.take(file.path)?.content?.decodeToString() shouldBe "first"
        source.take(file.path) shouldBe null
        file.writeText("second")
        source.load(file.path).content.decodeToString() shouldBe "second"

        listOf("first", "second").forEach { website.enqueue(MockResponse.Builder().body(it).build()) }
        val link = website.url("/latest.torrent").toString()
        source.load(link).content.decodeToString() shouldBe "first"
        source.load(link).content.decodeToString() shouldBe "second"
        source.take(link)?.content?.decodeToString() shouldBe "second"
    }

    test("forgets the first ones when they take too much memory") {
        val folder = folders.create()
        val source = source()
        val links = List(3) { index ->
            folder.resolve("$index.torrent").apply { writeBytes(ByteArray(15 * 1024 * 1024)) }.path
        }
        links.forEach { source.load(it) }
        links.map { source.take(it) != null } shouldBe listOf(false, true, true)
    }

    test("refuses the other links") {
        failureOf("https://example.org/film.mkv") shouldBe TorrentFailure.INVALID_LINK
    }
})
