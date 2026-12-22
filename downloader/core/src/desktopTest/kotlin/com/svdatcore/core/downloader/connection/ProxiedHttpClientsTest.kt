package com.svdatcore.core.downloader.connection

import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.Proxy
import com.svdatcore.core.downloader.connection.proxy.ProxyScriptException
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyType
import com.svdatcore.core.downloader.connection.proxy.SystemProxySelectorProvider
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.kotest.matchers.types.shouldNotBeSameInstanceAs
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private class FakeSelector : ProxySelector() {
    override fun select(uri: URI?) = listOf(java.net.Proxy.NO_PROXY)
    override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
}

class ProxiedHttpClientsTest : FunSpec({
    // without the proxy, no server can be found
    val directClient = OkHttpClient.Builder().dns { throw UnknownHostException(it) }.build()
    var systemSelector: ProxySelector? = null
    val proxyAddresses = mutableMapOf("proxy.test" to "127.0.0.1")
    val time = TestTimeSource()
    val clients = ProxiedHttpClients(
        directClient,
        object : SystemProxySelectorProvider {
            override fun getSystemProxySelector() = systemSelector
        },
        object : AutoConfigurableProxyProvider {
            override fun getAutoConfigurableProxy(uri: String): ProxySelector? = null
        },
        timeSource = time,
        findAddress = { host, port -> InetSocketAddress(proxyAddresses[host] ?: host, port) },
    )

    fun OkHttpClient.proxyAddress() = proxy?.address()

    fun manual(port: Int) =
        ProxyStrategy.ManualProxy(Proxy(ProxyType.HTTP, "proxy.test", port, "user", "secret"))

    test("without a proxy, the client is the same") {
        clients.getClient(ProxyStrategy.Direct) shouldBeSameInstanceAs directClient
    }

    test("a script which can't be read is not a reason to connect directly") {
        shouldThrow<ProxyScriptException> { clients.getClient(ProxyStrategy.ByScript("missing")) }
    }

    test("the connections of a proxy can be used again") {
        val client = clients.getClient(manual(8080))
        clients.getClient(manual(8080)) shouldBeSameInstanceAs client
        client.connectionPool shouldBeSameInstanceAs directClient.connectionPool
        client.proxyAddress() shouldBe InetSocketAddress("127.0.0.1", 8080)

        clients.getClient(manual(8081)).proxyAddress() shouldBe InetSocketAddress("127.0.0.1", 8081)
    }

    test("a proxy is found again when its address changes") {
        clients.getClient(manual(8080)).proxyAddress() shouldBe InetSocketAddress("127.0.0.1", 8080)
        proxyAddresses["proxy.test"] = "127.0.0.2"
        clients.getClient(manual(8080)).proxyAddress() shouldBe InetSocketAddress("127.0.0.2", 8080)
        proxyAddresses["proxy.test"] = "127.0.0.1"
    }

    test("the proxy is used for every host, even the ones that java.net.URI refuses") {
        val proxyServer = MockWebServer().also { it.start() }
        try {
            proxyServer.enqueue(MockResponse.Builder().body("from the proxy").build())
            val request = Request.Builder().url("http://my_files.test/file").build()
            val body = clients.getClient(manual(proxyServer.port)).newCall(request).execute().use { it.body.string() }
            body shouldBe "from the proxy"
        } finally {
            proxyServer.close()
        }
    }

    /** what a proxy which refuses the password receives, when a file is asked through it */
    fun requestsToRefusingProxy(address: String, block: (OkHttpClient, Request) -> Unit): List<RecordedRequest> {
        val proxyServer = MockWebServer().also {
            it.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) = MockResponse(code = 407)
            }
            it.start()
        }
        try {
            val client = clients.getClient(manual(proxyServer.port)).newBuilder()
                .callTimeout(10, TimeUnit.SECONDS)
                .build()
            block(client, Request.Builder().url(address).build())
            return List(proxyServer.requestCount) { proxyServer.takeRequest() }
        } finally {
            proxyServer.close()
        }
    }

    val credentials = Credentials.basic("user", "secret")

    test("a wrong password is given to the proxy only once") {
        val requests = requestsToRefusingProxy("http://files.test/file") { client, request ->
            client.newCall(request).execute().use { it.code } shouldBe 407
        }
        requests.map { it.headers["Proxy-Authorization"] } shouldBe listOf(null, credentials)
    }

    test("a wrong password is given only once for a secure link too") {
        val requests = requestsToRefusingProxy("https://files.test/file") { client, request ->
            shouldThrow<IOException> { client.newCall(request).execute() }
        }
        // for a tunnel, OkHttp does not wait until the proxy asks for the password
        requests.map { it.method to it.headers["Proxy-Authorization"] } shouldBe listOf("CONNECT" to credentials)
    }

    test("another proxy of the system gives another client") {
        systemSelector = FakeSelector()
        val client = clients.getClient(ProxyStrategy.UseSystem)
        client.proxySelector shouldBeSameInstanceAs systemSelector
        // the parts of a file begin together, they must share their connections even if each search gives a new object
        systemSelector = FakeSelector()
        clients.getClient(ProxyStrategy.UseSystem) shouldBeSameInstanceAs client

        time += 6.seconds
        clients.getClient(ProxyStrategy.UseSystem) shouldNotBeSameInstanceAs client
    }
})
