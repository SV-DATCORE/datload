package com.svdatcore.core.downloader.downloaditem.hls

import com.svdatcore.core.downloader.connection.Connection
import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer

private const val INIT = "#EXT-X-MAP:URI=\"init.mp4\""

class HLSResponseInfoTest : FunSpec({
    lateinit var server: MockWebServer

    beforeTest { server = MockWebServer().also { it.start() } }
    afterTest { server.close() }

    suspend fun check(vararg lines: String): HLSResponseInfo {
        val body = (listOf("#EXTM3U", "#EXT-X-VERSION:7", "#EXT-X-TARGETDURATION:4") + lines + "#EXT-X-ENDLIST")
            .joinToString("\n")
        server.enqueue(
            MockResponse.Builder().setHeader("Content-Type", "application/vnd.apple.mpegurl").body(body).build()
        )
        return testClient.connect(HLSDownloadCredentials(link = server.url("/film/index.m3u8").toString()), null, null)
            .use { HLSResponseInfo.fromConnection(it) }
    }

    context("streams that can be joined in one file are accepted") {
        withData(
            mapOf(
                ".ts" to listOf("#EXTINF:4,", "a.ts", "#EXTINF:4,", "b.ts"),
                "links without extension" to listOf("#EXTINF:4,", "chunk?id=1", "#EXTINF:4,", "chunk?id=2"),
                "links with an unknown extension" to
                        listOf("#EXTINF:4,", "chunk.php?id=1", "#EXTINF:4,", "chunk.php?id=2"),
                "fMP4" to listOf(INIT, "#EXTINF:4,", "a.m4s", "#EXTINF:4,", "b.m4s"),
                "fMP4 with another extension" to listOf(INIT, "#EXTINF:4,", "a.mp4?token=1", "#EXTINF:4,", "b"),
                "fMP4 that repeats its initialization" to
                        listOf(INIT, "#EXTINF:4,", "a.m4s", "#EXT-X-DISCONTINUITY", INIT, "#EXTINF:4,", "b.m4s"),
            )
        ) { lines ->
            check(*lines.toTypedArray()).duration shouldBe 8.0
        }
    }

    context("the others are refused with a reason") {
        withData(
            mapOf(
                "unknown segments" to (listOf("#EXTINF:4,", "a.aac") to "'aac'"),
                "fMP4 without initialization" to (listOf("#EXTINF:4,", "a.m4s") to "'m4s'"),
                "fMP4 that changes its initialization" to (listOf(
                    INIT, "#EXTINF:4,", "a.m4s",
                    "#EXT-X-DISCONTINUITY", "#EXT-X-MAP:URI=\"ad.mp4\"", "#EXTINF:4,", "b.m4s",
                ) to "initialization"),
                "fMP4 that starts after something else" to
                        (listOf("#EXTINF:4,", "a.ts", INIT, "#EXTINF:4,", "b.m4s") to "initialization"),
                "encrypted fMP4" to (listOf(
                    "#EXT-X-KEY:METHOD=SAMPLE-AES-CTR,URI=\"skd://key\"", INIT, "#EXTINF:4,", "a.m4s",
                ) to "Encrypted"),
            )
        ) { (lines, reason) ->
            shouldThrow<UnsupportedOperationException> { check(*lines.toTypedArray()) }.message shouldContain reason
        }
    }

    val shortPlaylist = "#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXTINF:4,\na.ts\n#EXT-X-ENDLIST\n"

    context("the type of a playlist is recognized even if its length is unknown") {
        withData(
            "application/vnd.apple.mpegurl; charset=utf-8",
            "application/x-mpegURL",
            "application/x-mpegurl;charset=UTF-8",
            "audio/mpegurl",
            "audio/x-mpegurl; charset=utf-8",
        ) { contentType ->
            server.enqueue(
                MockResponse.Builder().setHeader("Content-Type", contentType).chunkedBody(shortPlaylist, 16).build()
            )
            testClient.connect(HLSDownloadCredentials(link = server.url("/film").toString()), null, null)
                .use { HLSResponseInfo.fromConnection(it) }.duration shouldBe 4.0
        }
    }

    fun readPlaylistOf(size: Long): HLSResponseInfo {
        val content = Buffer().writeUtf8(shortPlaylist)
        val comment = "#" + "-".repeat(8 * 1024) + "\n"
        while (content.size < size) content.writeUtf8(comment)
        return HLSResponseInfo.fromConnection(
            Connection(
                source = content,
                contentLength = -1,
                responseInfo = HttpResponseInfo(
                    statusCode = 200,
                    message = "",
                    requestUrl = "http://localhost/film/index.m3u8",
                    responseHeaders = mapOf("content-type" to "application/vnd.apple.mpegurl"),
                ),
            )
        )
    }

    test("the playlist of a long video is accepted, but the memory is not filled by an endless one") {
        readPlaylistOf(size = 5L * 1024 * 1024).duration shouldBe 4.0
        shouldThrow<BadHLSResponseException> { readPlaylistOf(size = 33L * 1024 * 1024) }.message shouldContain "too big"
    }
})
