package com.svdatcore.core.downloader.downloaditem.hls

import com.svdatcore.core.downloader.connection.OkHttpHttpDownloaderClient
import com.svdatcore.core.downloader.connection.UserAgentProvider
import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategyProvider
import com.svdatcore.core.downloader.connection.proxy.SystemProxySelectorProvider
import com.svdatcore.core.downloader.exception.UnSuccessfulResponseException
import com.svdatcore.core.downloader.part.MediaSegment
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okio.buffer
import java.net.ProxySelector

private val client = OkHttpHttpDownloaderClient(
    okHttpClient = OkHttpClient(),
    customUserAgentProvider = object : UserAgentProvider {
        override fun getUserAgent(): String? = null
    },
    proxyStrategyProvider = object : ProxyStrategyProvider {
        override fun getProxyStrategyFor(url: String): ProxyStrategy = ProxyStrategy.Direct
    },
    systemProxySelectorProvider = object : SystemProxySelectorProvider {
        override fun getSystemProxySelector(): ProxySelector? = null
    },
    autoConfigurableProxyProvider = object : AutoConfigurableProxyProvider {
        override fun getAutoConfigurableProxy(uri: String): ProxySelector? = null
    },
)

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

    fun downloaderOf(segmentLink: String) = HLSPartDownloader(
        part = MediaSegment(segmentIndex = 0, link = segmentLink, duration = 2.0),
        getDestWriter = { error("nothing is written in these tests") },
        credentials = HLSDownloadCredentials(
            link = playlistServer.urlOn("127.0.0.1", "/360/index.m3u8"),
            headers = mapOf("cookie" to "session=1", "referer" to "https://site.example/film"),
        ),
        client = client,
        speedLimiters = emptyList(),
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
})
