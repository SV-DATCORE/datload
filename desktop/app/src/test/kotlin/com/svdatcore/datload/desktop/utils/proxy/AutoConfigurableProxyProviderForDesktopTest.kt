package com.svdatcore.datload.desktop.utils.proxy

import com.sun.net.httpserver.HttpServer
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.URI

private const val EXPIRED = "Mon, 01 Jan 2001 00:00:00 GMT"

/** gives [script], or an error when it is null */
private class ScriptServer : AutoCloseable {
    @Volatile
    var script: String? = null

    @Volatile
    var expires: String? = null

    @Volatile
    var requestCount = 0
        private set

    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/") { exchange ->
            requestCount++
            val body = script.orEmpty().encodeToByteArray()
            expires?.let { exchange.responseHeaders["Expires"] = it }
            exchange.sendResponseHeaders(if (script == null) 503 else 200, body.size.toLong().takeIf { it > 0 } ?: -1)
            exchange.responseBody.use { it.write(body) }
        }
        start()
    }
    val address = "http://127.0.0.1:${server.address.port}/proxy.pac"

    override fun close() = server.stop(0)
}

private fun scriptWhichAnswers(answer: String) = "function FindProxyForURL(url, host) { return \"$answer\"; }"

private fun proxy(port: Int) = Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("proxy.test", port))

class AutoConfigurableProxyProviderForDesktopTest : FunSpec({
    fun withServer(block: (server: ScriptServer, provider: AutoConfigurableProxyProviderForDesktop) -> Unit) =
        ScriptServer().use { block(it, AutoConfigurableProxyProviderForDesktop(ProxyCachingConfig.default())) }

    fun ProxySelector.chosenFor(host: String) = select(URI("https://$host/file"))
    fun ProxySelector.fail(proxy: Proxy) =
        connectFailed(URI("https://files.test/file"), proxy.address(), IOException("refused"))

    test("the script chooses the proxies, and is read only once") {
        withServer { server, provider ->
            server.script = scriptWhichAnswers("PROXY proxy.test:1; PROXY proxy.test:2")
            val selector = provider.getAutoConfigurableProxy(server.address).shouldNotBeNull()
            selector.chosenFor("files.test") shouldBe listOf(proxy(1), proxy(2))
            provider.getAutoConfigurableProxy(server.address) shouldBeSameInstanceAs selector
            server.requestCount shouldBe 1
        }
    }

    test("the script can choose a direct connection") {
        withServer { server, provider ->
            server.script = scriptWhichAnswers("DIRECT")
            val selector = provider.getAutoConfigurableProxy(server.address).shouldNotBeNull()
            selector.chosenFor("files.test") shouldBe listOf(Proxy.NO_PROXY)
        }
    }

    test("a script which can't be read is asked again by the next request") {
        withServer { server, provider ->
            provider.getAutoConfigurableProxy(server.address) shouldBe null
            // what a hotel answers before the guest signs in
            server.script = "<html>Welcome</html>"
            provider.getAutoConfigurableProxy(server.address) shouldBe null

            server.script = scriptWhichAnswers("PROXY proxy.test:1")
            val selector = provider.getAutoConfigurableProxy(server.address).shouldNotBeNull()
            selector.chosenFor("files.test") shouldBe listOf(proxy(1))
        }
    }

    test("a script which has expired and can't be read anymore is still used") {
        withServer { server, provider ->
            server.script = scriptWhichAnswers("PROXY proxy.test:1")
            server.expires = EXPIRED
            val selector = provider.getAutoConfigurableProxy(server.address).shouldNotBeNull()
            server.script = null
            selector.chosenFor("first.test") shouldBe listOf(proxy(1))
            selector.chosenFor("second.test") shouldBe listOf(proxy(1))

            server.script = scriptWhichAnswers("PROXY proxy.test:2")
            selector.chosenFor("third.test") shouldBe listOf(proxy(2))
        }
    }

    test("when no proxy answers, only the script can allow a direct connection") {
        withServer { server, provider ->
            server.script = scriptWhichAnswers("PROXY proxy.test:1; PROXY proxy.test:2")
            val strict = provider.getAutoConfigurableProxy(server.address).shouldNotBeNull()
            strict.fail(proxy(1))
            strict.chosenFor("files.test") shouldBe listOf(proxy(2))
            strict.fail(proxy(2))
            strict.chosenFor("files.test") shouldBe listOf(proxy(1), proxy(2))
        }
        withServer { server, provider ->
            server.script = scriptWhichAnswers("PROXY proxy.test:1; DIRECT")
            val tolerant = provider.getAutoConfigurableProxy(server.address).shouldNotBeNull()
            tolerant.fail(proxy(1))
            tolerant.chosenFor("files.test") shouldBe listOf(Proxy.NO_PROXY)
        }
    }
})
