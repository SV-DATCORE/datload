package com.svdatcore.core.downloader.connection.ftp

import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.Proxy
import com.svdatcore.core.downloader.connection.proxy.ProxyScriptException
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategyProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyType
import com.svdatcore.core.downloader.connection.proxy.SystemProxySelectorProvider
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import okhttp3.Credentials
import okhttp3.Dns
import okio.buffer
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ProxySelector
import java.net.ServerSocket
import java.net.SocketAddress
import java.net.URI
import java.net.UnknownHostException
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

private class SystemRoutes(private vararg val proxies: java.net.Proxy) : ProxySelector() {
    val asked = mutableListOf<URI>()

    override fun select(uri: URI) = proxies.toList().also { asked += uri }
    override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
}

private fun clientWith(
    strategy: ProxyStrategy = ProxyStrategy.Direct,
    systemSelector: ProxySelector? = null,
    dns: Dns = Dns { if (it == "ftp.test") listOf(localhost) else throw UnknownHostException(it) },
) = FtpDownloaderClient(
    dns = dns,
    proxyStrategyProvider = object : ProxyStrategyProvider {
        override fun getProxyStrategyFor(url: String) = strategy
    },
    systemProxySelectorProvider = object : SystemProxySelectorProvider {
        override fun getSystemProxySelector() = systemSelector
    },
    autoConfigurableProxyProvider = object : AutoConfigurableProxyProvider {
        override fun getAutoConfigurableProxy(uri: String): ProxySelector? = null
    },
)

class FtpDownloaderClientTest : FunSpec({
    val content = Random(3).nextBytes(300_000)
    val files = mapOf("pub/file.bin" to content, "été.txt" to content, "Film [1080p].mkv" to content)
    val noDns = Dns { throw UnknownHostException(it) }

    fun FakeFtpServer.file(path: String = "pub/file.bin") = HttpDownloadCredentials("ftp://ftp.test:$port/$path")

    test("the size, the date and the resuming are found") {
        FakeFtpServer(files).use { server ->
            val info = clientWith().test(server.file())
            info.isSuccessFul shouldBe true
            info.totalLength shouldBe content.size
            info.resumeSupport shouldBe true
            info.fileName shouldBe "file.bin"
            info.lastModified shouldBe "Thu, 29 Feb 2024 12:34:56 GMT"
        }
    }

    test("a part of the file can be asked") {
        FakeFtpServer(files).use { server ->
            clientWith().connect(server.file(), 1000, 250_999).use { connection ->
                connection.contentLength shouldBe 250_000
                connection.responseInfo.contentRange?.range shouldBe 1000L..250_999L
                connection.source.buffer().readByteArray() shouldBe content.copyOfRange(1000, 251_000)
            }
            clientWith().connect(server.file(), 200_000, null).use { connection ->
                connection.source.buffer().readByteArray() shouldBe content.copyOfRange(200_000, content.size)
            }
        }
    }

    test("without resuming, the whole file is given") {
        FakeFtpServer(files, supportsRestart = false).use { server ->
            val info = clientWith().test(server.file())
            info.resumeSupport shouldBe false
            info.totalLength shouldBe content.size
            clientWith().connect(server.file(), 0, null).use { connection ->
                connection.responseInfo.statusCode shouldBe 200
                connection.source.buffer().readByteArray() shouldBe content
            }
        }
    }

    test("a file without a known size is received until its end") {
        FakeFtpServer(files, supportsSize = false).use { server ->
            clientWith().test(server.file()).run {
                isSuccessFul shouldBe true
                totalLength.shouldBeNull()
            }
            clientWith().connect(server.file(), 0, null).use { connection ->
                connection.contentLength shouldBe -1
                connection.source.buffer().readByteArray() shouldBe content
            }
        }
    }

    test("a transfer that the server gives up is not a complete file") {
        FakeFtpServer(files, supportsSize = false, cutAfter = 100_000).use { server ->
            clientWith().connect(server.file(), null, null).use { connection ->
                shouldThrow<IOException> { connection.source.buffer().readByteArray() }
            }
        }
    }

    test("an old server without EPSV works, even with a wrong address in its answer") {
        FakeFtpServer(files, supportsEpsv = false).use { server ->
            clientWith().connect(server.file(), 0, null).use { connection ->
                connection.source.buffer().readByteArray() shouldBe content
            }
        }
    }

    test("the names with accents are found") {
        FakeFtpServer(files).use { server ->
            clientWith().test(server.file("%C3%A9t%C3%A9.txt")).run {
                totalLength shouldBe content.size
                fileName shouldBe "été.txt"
            }
        }
    }

    test("the account of the download or of the link is used") {
        FakeFtpServer(files, account = "jo" to "p@ss").use { server ->
            val client = clientWith()
            client.test(server.file()).run {
                requiresAuth shouldBe true
                requireBasicAuth shouldBe true
            }
            client.test(server.file().copy(username = "jo", password = "p@ss")).isSuccessFul shouldBe true
            val withAccount = HttpDownloadCredentials("ftp://jo:p%40ss@ftp.test:${server.port}/pub/file.bin")
            client.test(withAccount).run {
                isSuccessFul shouldBe true
                requestUrl shouldNotContain "ss@"
            }
        }
    }

    test("a password can't add a command") {
        FakeFtpServer(files).use { server ->
            shouldThrow<IllegalArgumentException> {
                clientWith().connect(server.file().copy(username = "jo", password = "x\r\nDELE pub/file.bin"), 0, null)
            }
            server.commands shouldBe emptyList()
        }
    }

    test("a missing file has the status of a missing page") {
        FakeFtpServer(files).use { server ->
            clientWith().test(server.file("pub/other.bin")).statusCode shouldBe 404
            clientWith().connect(server.file("pub/other.bin"), 0, null).use {
                it.responseInfo.statusCode shouldBe 404
            }
        }
        FakeFtpServer(files, supportsSize = false).use { server ->
            clientWith().connect(server.file("pub/other.bin"), 0, null).use {
                it.responseInfo.statusCode shouldBe 404
            }
        }
    }

    listOf("421 There are too many connections", "530 Sorry, the maximum number of clients is reached").forEach { reply ->
        test("a server with too many connections is busy: $reply") {
            FakeFtpServer(files, maxConnections = 0, tooManyConnectionsReply = reply).use { server ->
                clientWith().connect(server.file(), 0, null).use { it.responseInfo.statusCode shouldBe 503 }
            }
        }
    }

    test("the next address of the server is tried") {
        FakeFtpServer(files).use { server ->
            val closedAddress = java.net.InetAddress.getByName("127.0.0.2")
            clientWith(dns = { listOf(closedAddress, localhost) }).test(server.file()).isSuccessFul shouldBe true
        }
    }

    test("a connection can be aborted during a read") {
        FakeFtpServer(files, pauseBetweenBlocks = 5_000).use { server ->
            val connection = clientWith().connect(server.file(), 0, null)
            coroutineScope {
                val reading = async(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { connection.source.buffer().readByteArray() }.isFailure
                }
                delay(200.milliseconds)
                measureTime {
                    connection.abort()
                    reading.await() shouldBe true
                } shouldBeLessThan 2.seconds
            }
        }
    }

    test("a request can be cancelled while the server says nothing") {
        ServerSocket(0, 1, localhost).use { silentServer ->
            coroutineScope {
                val request = async {
                    clientWith().test(HttpDownloadCredentials("ftp://ftp.test:${silentServer.localPort}/a.bin"))
                }
                delay(300.milliseconds)
                measureTime { request.cancelAndJoin() } shouldBeLessThan 2.seconds
            }
        }
    }

    test("an HTTP proxy opens the tunnels, it is the only one to know the server") {
        val authorization = Credentials.basic("user", "secret")
        FakeFtpServer(files, supportsEpsv = false).use { server ->
            FakeProxy(isSocks = false, requiredAuthorization = authorization).use { proxy ->
                fun manual(password: String) = ProxyStrategy.ManualProxy(
                    Proxy(ProxyType.HTTP, "127.0.0.1", proxy.port, "user", password)
                )
                clientWith(manual("secret"), dns = noDns).connect(server.file(), 0, null).use {
                    it.source.buffer().readByteArray() shouldBe content
                }
                proxy.targets.size shouldBe 2
                proxy.targets.all { it.startsWith("ftp.test:") } shouldBe true
                shouldThrow<IOException> { clientWith(manual("wrong"), dns = noDns).connect(server.file(), 0, null) }
            }
        }
    }

    test("a SOCKS proxy is used too") {
        FakeFtpServer(files).use { server ->
            FakeProxy(isSocks = true).use { proxy ->
                val strategy = ProxyStrategy.ManualProxy(
                    Proxy(ProxyType.SOCKS, "127.0.0.1", proxy.port, null, null)
                )
                clientWith(strategy, dns = noDns).connect(server.file(), 0, null).use {
                    it.source.buffer().readByteArray() shouldBe content
                }
                proxy.targets shouldContain "ftp.test:${server.port}"
            }
        }
    }

    test("the system chooses the proxy of the link, without its account") {
        FakeFtpServer(files).use { server ->
            FakeProxy(isSocks = false).use { proxy ->
                val selector = SystemRoutes(
                    java.net.Proxy(
                        java.net.Proxy.Type.HTTP,
                        InetSocketAddress.createUnresolved("127.0.0.1", proxy.port),
                    )
                )
                clientWith(ProxyStrategy.UseSystem, selector, noDns)
                    .test(HttpDownloadCredentials("ftp://jo:secret@ftp.test:${server.port}/pub/file.bin"))
                    .isSuccessFul shouldBe true
                proxy.targets.shouldNotBeEmpty()
                selector.asked.first().toString() shouldBe "ftp://ftp.test:${server.port}/"
            }
        }
    }

    test("the system can choose the proxy of a file whose name has brackets") {
        FakeFtpServer(files).use { server ->
            clientWith(ProxyStrategy.UseSystem, SystemRoutes(java.net.Proxy.NO_PROXY))
                .test(server.file("Film [1080p].mkv")).isSuccessFul shouldBe true
        }
    }

    test("nobody has to find the address of a server given by its address") {
        FakeFtpServer(files).use { server ->
            clientWith(dns = noDns)
                .test(HttpDownloadCredentials("ftp://127.0.0.1:${server.port}/pub/file.bin")).isSuccessFul shouldBe true
        }
    }

    test("the server is never reached directly when the script of the proxy can't be read") {
        FakeFtpServer(files).use { server ->
            shouldThrow<ProxyScriptException> {
                clientWith(ProxyStrategy.ByScript("http://proxy.test/a.pac")).connect(server.file(), 0, null)
            }
            server.commands shouldBe emptyList()
        }
    }
})
