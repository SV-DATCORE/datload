package com.svdatcore.datload.desktop.youtube.ytdlp

import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.Proxy
import com.svdatcore.core.downloader.connection.proxy.ProxyScriptException
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategyProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyType
import com.svdatcore.core.downloader.connection.proxy.SystemProxySelectorProvider
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.TimeUnit

class YouTubeProxyTest : FunSpec({
    val github = URI("https://github.com/yt-dlp/yt-dlp")

    class FixedSelector(private vararg val proxies: java.net.Proxy) : ProxySelector() {
        override fun select(uri: URI) = proxies.toList()
        override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) = Unit
    }

    class Settings(var strategy: ProxyStrategy) {
        var system: ProxySelector? = null
        var script: ProxySelector? = null
        var askedLinks = emptyList<String>()
        var askedScripts = emptyList<String>()
        val proxy = YouTubeProxy(
            strategyProvider = object : ProxyStrategyProvider {
                override fun getProxyStrategyFor(url: String): ProxyStrategy {
                    askedLinks = askedLinks + url
                    return strategy
                }
            },
            systemProvider = object : SystemProxySelectorProvider {
                override fun getSystemProxySelector() = system
            },
            scriptProvider = object : AutoConfigurableProxyProvider {
                override fun getAutoConfigurableProxy(uri: String): ProxySelector? {
                    askedScripts = askedScripts + uri
                    return script
                }
            },
        )
    }

    fun http(host: String, port: Int) =
        java.net.Proxy(java.net.Proxy.Type.HTTP, InetSocketAddress.createUnresolved(host, port))

    fun manual(type: ProxyType = ProxyType.HTTP, username: String? = null, password: String? = null) =
        ProxyStrategy.ManualProxy(Proxy(type, "127.0.0.1", 3128, username, password))

    test("yt-dlp gets the proxy chosen for YouTube in the settings") {
        val settings = Settings(manual())
        settings.proxy.environment()["HTTPS_PROXY"] shouldBe "http://127.0.0.1:3128"
        settings.askedLinks shouldContain "https://www.youtube.com/"
    }

    test("the choice is read again each time, it can change while the app runs") {
        val settings = Settings(ProxyStrategy.Direct)
        settings.proxy.selector.select(github) shouldBe listOf(java.net.Proxy.NO_PROXY)
        settings.strategy = manual(ProxyType.SOCKS)
        val chosen = settings.proxy.selector.select(github).single()
        chosen.type() shouldBe java.net.Proxy.Type.SOCKS
        (chosen.address() as InetSocketAddress).port shouldBe 3128
        settings.askedLinks shouldContain github.toString()
    }

    test("the system and the script choose a proxy for each address") {
        val settings = Settings(ProxyStrategy.UseSystem)
        settings.system = FixedSelector(http("system", 1))
        settings.script = FixedSelector(http("script", 2))
        settings.proxy.selector.select(github) shouldBe listOf(http("system", 1))
        settings.strategy = ProxyStrategy.ByScript("https://corp/proxy.pac")
        settings.proxy.selector.select(github) shouldBe listOf(http("script", 2))
        settings.askedScripts shouldBe listOf("https://corp/proxy.pac")
    }

    test("without any proxy the connection is direct") {
        val settings = Settings(ProxyStrategy.UseSystem)
        settings.proxy.selector.select(github) shouldBe listOf(java.net.Proxy.NO_PROXY)
        settings.strategy = ProxyStrategy.ByScript("https://corp/proxy.pac")
        settings.script = FixedSelector()
        settings.proxy.selector.select(github) shouldBe listOf(java.net.Proxy.NO_PROXY)
        // only tells the selector that answered
        settings.proxy.selector.connectFailed(github, InetSocketAddress(1), IOException("refused"))
    }

    test("a script which can't be read stops the request at once, until it can be read") {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse())
            val settings = Settings(ProxyStrategy.ByScript("missing"))
            val client = settings.proxy.applyTo(OkHttpClient.Builder()).callTimeout(10, TimeUnit.SECONDS).build()
            val request = Request.Builder().url(server.url("/asset")).build()
            shouldThrow<ProxyScriptException> { client.newCall(request).execute() }
            settings.proxy.selector.select(github) shouldNotContain java.net.Proxy.NO_PROXY

            settings.script = FixedSelector(java.net.Proxy.NO_PROXY)
            client.newCall(request).execute().use { it.code } shouldBe 200
        }
    }

    test("a client sends the proxy's password to the proxy, once") {
        MockWebServer().use { server ->
            server.start()
            val settings = Settings(
                ProxyStrategy.ManualProxy(Proxy(ProxyType.HTTP, server.hostName, server.port, "jo", "secret"))
            )
            repeat(2) { server.enqueue(MockResponse(code = 407, headers = okhttp3.Headers.EMPTY)) }
            val client = settings.proxy.applyTo(OkHttpClient.Builder()).build()
            val code = client.newCall(Request.Builder().url("http://tools.example/asset").build())
                .execute().use { it.code }
            code shouldBe 407
            server.requestCount shouldBe 2
            val (first, second) = List(2) { server.takeRequest() }
            first.requestLine shouldContain "http://tools.example/asset"
            first.headers["Proxy-Authorization"] shouldBe null
            second.headers["Proxy-Authorization"] shouldBe Credentials.basic("jo", "secret")
        }
    }

    test("a proxy without a user name gets no password") {
        MockWebServer().use { server ->
            server.start()
            val settings = Settings(
                ProxyStrategy.ManualProxy(Proxy(ProxyType.HTTP, server.hostName, server.port, null, null))
            )
            server.enqueue(MockResponse(code = 407, headers = okhttp3.Headers.EMPTY))
            settings.proxy.applyTo(OkHttpClient.Builder()).build()
                .newCall(Request.Builder().url("http://tools.example/asset").build())
                .execute().use { it.code shouldBe 407 }
            server.requestCount shouldBe 1
        }
    }
})
