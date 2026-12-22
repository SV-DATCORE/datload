package com.svdatcore.datload.desktop.youtube.ytdlp

import com.svdatcore.core.downloader.connection.proxy.Proxy
import com.svdatcore.core.downloader.connection.proxy.ProxyScriptException
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyType
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.net.InetSocketAddress
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.io.IOException

class ProxyEnvironmentTest : FunSpec({
    fun environment(strategy: ProxyStrategy, script: ProxySelector? = null, system: ProxySelector? = null) =
        ProxyEnvironment.of(strategy, scriptSelector = { script }, systemSelector = { system })

    fun selector(vararg proxies: java.net.Proxy) = object : ProxySelector() {
        override fun select(uri: URI) = proxies.toList()
        override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) = Unit
    }

    test("a direct connection also ignores the proxies of the environment") {
        val direct = environment(ProxyStrategy.Direct)
        listOf("HTTP_PROXY", "HTTPS_PROXY", "ALL_PROXY").forEach { direct[it] shouldBe "" }
        direct["NO_PROXY"] shouldBe "*"
    }

    test("the lower case variables are set too, they win on Linux") {
        val variables = environment(ProxyStrategy.ManualProxy(Proxy(ProxyType.HTTP, "proxy.local", 8080, null, null)))
        variables["https_proxy"] shouldBe "http://proxy.local:8080"
        variables["no_proxy"] shouldBe ""
    }

    test("a manual proxy keeps its encoded credentials") {
        val proxy = Proxy(ProxyType.HTTP, "proxy.local", 8080, "jo@e", "p:w/d")
        environment(ProxyStrategy.ManualProxy(proxy))["HTTPS_PROXY"] shouldBe "http://jo%40e:p%3Aw%2Fd@proxy.local:8080"
    }

    test("a SOCKS proxy resolves the names by itself") {
        val proxy = Proxy(ProxyType.SOCKS, "127.0.0.1", 1080, null, null)
        environment(ProxyStrategy.ManualProxy(proxy))["HTTPS_PROXY"] shouldBe "socks5h://127.0.0.1:1080"
    }

    test("a script and the system are asked for YouTube's address") {
        val http = java.net.Proxy(java.net.Proxy.Type.HTTP, InetSocketAddress.createUnresolved("corp", 3128))
        environment(ProxyStrategy.ByScript("http://pac"), script = selector(http))["HTTPS_PROXY"] shouldBe "http://corp:3128"
        environment(ProxyStrategy.UseSystem, system = selector(http))["HTTPS_PROXY"] shouldBe "http://corp:3128"
    }

    test("without an answer nothing is imposed") {
        environment(ProxyStrategy.UseSystem) shouldBe emptyMap()
    }

    test("the proxies of the environment are ignored when the system or the script wants a direct connection") {
        val direct = environment(ProxyStrategy.Direct)
        val answer = selector(java.net.Proxy.NO_PROXY)
        environment(ProxyStrategy.UseSystem, system = answer) shouldBe direct
        environment(ProxyStrategy.ByScript("http://pac"), script = answer) shouldBe direct
        ProxyEnvironment.hasProxy(direct) shouldBe false
    }

    test("nothing is started without the script which chooses the proxy") {
        shouldThrow<ProxyScriptException> { environment(ProxyStrategy.ByScript("http://pac")) }
    }
})
