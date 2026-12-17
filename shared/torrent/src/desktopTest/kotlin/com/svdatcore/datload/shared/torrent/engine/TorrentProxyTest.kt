package com.svdatcore.datload.shared.torrent.engine

import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.Proxy
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyType
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import com.svdatcore.datload.shared.torrent.strategyOf
import com.svdatcore.datload.shared.torrent.systemProxy
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy as JavaProxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

class TorrentProxyTest : FunSpec({
    fun selectorOf(vararg proxies: JavaProxy) = object : ProxySelector() {
        override fun select(uri: URI): List<JavaProxy> = proxies.toList()
        override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) = Unit
    }

    fun javaProxy(type: JavaProxy.Type, port: Int) =
        JavaProxy(type, InetSocketAddress.createUnresolved("proxy.example", port))

    fun proxyFor(strategy: ProxyStrategy, selector: ProxySelector? = null) = TorrentProxy(
        strategyProvider = strategyOf(strategy),
        systemProvider = systemProxy(selector),
        scriptProvider = object : AutoConfigurableProxyProvider {
            override fun getAutoConfigurableProxy(uri: String): ProxySelector? = selector.takeIf { uri == "script" }
        },
    ).current()

    val manual = Proxy(ProxyType.SOCKS, "127.0.0.1", 9050, "user", "secret")
    val http = javaProxy(JavaProxy.Type.HTTP, 8080)
    val socks = javaProxy(JavaProxy.Type.SOCKS, 1080)

    test("no proxy, or the one of the settings") {
        proxyFor(ProxyStrategy.Direct, selectorOf(http)) shouldBe null
        proxyFor(ProxyStrategy.ManualProxy(manual)) shouldBe manual
    }

    test("the first one that the system chooses") {
        proxyFor(ProxyStrategy.UseSystem, selectorOf(http, socks)) shouldBe
                Proxy(ProxyType.HTTP, "proxy.example", 8080, null, null)
        proxyFor(ProxyStrategy.UseSystem, selectorOf(JavaProxy.NO_PROXY, http)) shouldBe null
        proxyFor(ProxyStrategy.UseSystem, selectorOf()) shouldBe null
        proxyFor(ProxyStrategy.UseSystem, null) shouldBe null
    }

    test("the one of the script") {
        proxyFor(ProxyStrategy.ByScript("script"), selectorOf(socks)) shouldBe
                Proxy(ProxyType.SOCKS, "proxy.example", 1080, null, null)
        proxyFor(ProxyStrategy.ByScript("script"), selectorOf(JavaProxy.NO_PROXY)) shouldBe null
    }

    test("without its script nothing goes directly to strangers") {
        shouldThrow<TorrentException> { proxyFor(ProxyStrategy.ByScript("missing script"), selectorOf(socks)) }
            .failure shouldBe TorrentFailure.PROXY_UNKNOWN
    }
})
