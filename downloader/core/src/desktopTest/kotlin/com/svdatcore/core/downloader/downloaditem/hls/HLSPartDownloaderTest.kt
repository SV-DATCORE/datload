package com.svdatcore.core.downloader.downloaditem.hls

import com.svdatcore.core.downloader.exception.FileChangedException
import com.svdatcore.core.downloader.exception.ServerPartIsNotTheSameAsWeExpectException
import com.svdatcore.core.downloader.exception.UnSuccessfulResponseException
import com.svdatcore.core.downloader.part.MediaSegment
import com.svdatcore.core.downloader.part.SegmentByteRange
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.buffer

/** Both names lead to this computer, but they are two websites for a browser. */
private fun MockWebServer.urlOn(host: String, path: String): String =
    url(path).newBuilder().host(host).build().toString()

class HLSPartDownloaderTest : FunSpec({
    lateinit var playlistServer: MockWebServer
    lateinit var otherServer: MockWebServer

    beforeTest {
        playlistServer = MockWebServer().also { it.start() }
        otherServer = MockWebServer().also { it.start() }
    }

    afterTest {
        playlistServer.close()
        otherServer.close()
    }

    fun downloaderOf(
        segmentLink: String,
        byteRange: SegmentByteRange? = null,
        isTransportStreamStart: Boolean = false,
    ) = HLSPartDownloader(
        part = MediaSegment(segmentIndex = 0, link = segmentLink, duration = 2.0, byteRange = byteRange),
        getDestWriter = { error("nothing is written in these tests") },
        credentials = HLSDownloadCredentials(
            link = playlistServer.urlOn("127.0.0.1", "/360/index.m3u8"),
            headers = mapOf("cookie" to "session=1", "referer" to "https://site.example/film"),
        ),
        client = testClient,
        speedLimiters = emptyList(),
        isTransportStreamStart = isTransportStreamStart,
    )

    test("a segment is requested the way the browser requested the playlist") {
        playlistServer.enqueue(MockResponse.Builder().body("segment").build())

        val content = downloaderOf("part0.ts").connectAndVerify().use { it.source.buffer().readUtf8() }

        content shouldBe "segment"
        val request = playlistServer.takeRequest()
        request.url.encodedPath shouldBe "/360/part0.ts"
        request.headers["cookie"] shouldBe "session=1"
        request.headers["referer"] shouldBe "https://site.example/film"
    }

    test("a segment of another server is requested without the cookies") {
        otherServer.enqueue(MockResponse.Builder().body("segment").build())

        downloaderOf(otherServer.url("/part0.ts").toString()).connectAndVerify().close()

        val request = otherServer.takeRequest()
        request.headers["cookie"].shouldBeNull()
        request.headers["referer"] shouldBe "https://site.example/film"
    }

    test("cookies do not follow a redirection to another website") {
        val otherSite = otherServer.urlOn("localhost", "/part0.ts")
        playlistServer.enqueue(MockResponse.Builder().code(302).setHeader("Location", otherSite).build())
        otherServer.enqueue(MockResponse.Builder().body("segment").build())

        downloaderOf("part0.ts").connectAndVerify().close()

        playlistServer.takeRequest().headers["cookie"] shouldBe "session=1"
        val redirected = otherServer.takeRequest()
        redirected.headers["cookie"].shouldBeNull()
        redirected.headers["referer"] shouldBe "https://site.example/film"
    }

    test("cookies follow a redirection inside the same website") {
        playlistServer.enqueue(MockResponse.Builder().code(302).setHeader("Location", "/moved/part0.ts").build())
        playlistServer.enqueue(MockResponse.Builder().body("segment").build())

        downloaderOf("part0.ts").connectAndVerify().close()

        playlistServer.takeRequest()
        val redirected = playlistServer.takeRequest()
        redirected.url.encodedPath shouldBe "/moved/part0.ts"
        redirected.headers["cookie"] shouldBe "session=1"
    }

    test("a refused segment is an error, not a cancellation") {
        playlistServer.enqueue(MockResponse.Builder().code(403).build())

        shouldThrow<UnSuccessfulResponseException> {
            downloaderOf("part0.ts").connectAndVerify()
        }.code shouldBe 403
    }

    test("a segment that is a piece of a file only asks for this piece") {
        playlistServer.enqueue(
            MockResponse.Builder().code(206).setHeader("Content-Range", "bytes 10-16/100").body("segment").build()
        )

        val content = downloaderOf("film.mp4", SegmentByteRange(from = 10, length = 7))
            .connectAndVerify().use { it.source.buffer().readUtf8() }

        content shouldBe "segment"
        playlistServer.takeRequest().headers["range"] shouldBe "bytes=10-16"
    }

    test("a server that sends something else than the piece is an error") {
        playlistServer.enqueue(MockResponse.Builder().body("the whole file").build())
        playlistServer.enqueue(
            MockResponse.Builder().code(206).setHeader("Content-Range", "bytes 0-6/100").body("another").build()
        )

        repeat(2) {
            shouldThrow<ServerPartIsNotTheSameAsWeExpectException> {
                downloaderOf("film.mp4", SegmentByteRange(from = 10, length = 7)).connectAndVerify()
            }
        }
    }

    test("a whole file is accepted when the piece is the whole file") {
        playlistServer.enqueue(MockResponse.Builder().body("segment").build())

        downloaderOf("init.mp4", SegmentByteRange(from = 0, length = 7)).connectAndVerify().close()
    }

    suspend fun readStart(link: String, content: String, contentType: String): String {
        playlistServer.enqueue(MockResponse.Builder().setHeader("Content-Type", contentType).body(content).build())
        return downloaderOf(link, isTransportStreamStart = true)
            .connectAndVerify().use { it.source.buffer().readUtf8() }
    }

    test("the start of a .ts stream is read to its end") {
        readStart("chunk?id=1", "G<video>", "video/mp2t") shouldBe "G<video>"
        readStart("chunk?id=1", "G<video>", "application/octet-stream") shouldBe "G<video>"
        // some servers don't know this type of file
        readStart("a.ts", "G<video>", "text/html") shouldBe "G<video>"
        // the name says what it is: the players accept a few other bytes before the video
        readStart("a.ts", "<video>", "video/mp2t") shouldBe "<video>"
    }

    test("a page is not the start of a .ts stream") {
        shouldThrow<FileChangedException.GotAWebPage> { readStart("chunk?id=1", "<html>", "text/html; charset=utf-8") }
        shouldThrow<FileChangedException.GotAWebPage> { readStart("a.ts", "<html>", "text/html") }
        shouldThrow<NotTransportStreamException> { readStart("chunk?id=1", "{error: 1}", "application/json") }
        shouldThrow<NotTransportStreamException> { readStart("chunk?id=1", "", "video/mp2t") }
    }
})
