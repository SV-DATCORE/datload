package com.svdatcore.core.downloader.connection.ftp

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.downloader.DownloadSettings
import com.svdatcore.core.downloader.DownloaderRegistry
import com.svdatcore.core.downloader.NewDownloadItemProps
import com.svdatcore.core.downloader.connection.MultiProtocolDownloaderClient
import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.NoopSystemProxySelectorProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategyProvider
import com.svdatcore.core.downloader.db.MemoryDownloadListDB
import com.svdatcore.core.downloader.db.MemoryDownloadPartStatesDB
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.EmptyContext
import com.svdatcore.core.downloader.downloaditem.hls.testClient
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadItem
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloader
import com.svdatcore.core.downloader.utils.EmptyFileCreator
import com.svdatcore.core.downloader.utils.IDiskStat
import com.svdatcore.core.downloader.utils.OnDuplicateStrategy
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.cancel
import okhttp3.Dns
import java.io.File
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

private const val CONNECTIONS = 4

class FtpDownloadJobTest : FunSpec({
    val folder = tempdir()
    val content = Random(7).nextBytes(8 * 1024 * 1024 + 321)
    val client = MultiProtocolDownloaderClient(
        http = testClient,
        ftp = FtpDownloaderClient(
            dns = Dns { listOf(localhost) },
            proxyStrategyProvider = object : ProxyStrategyProvider {
                override fun getProxyStrategyFor(url: String) = ProxyStrategy.Direct
            },
            systemProxySelectorProvider = NoopSystemProxySelectorProvider(),
            autoConfigurableProxyProvider = AutoConfigurableProxyProvider.NoOp(),
        ),
    )

    fun createManager(name: String) = DownloadManager(
        dlListDb = MemoryDownloadListDB(),
        partListDb = MemoryDownloadPartStatesDB(),
        settings = DownloadSettings(defaultThreadCount = CONNECTIONS),
        emptyFileCreator = EmptyFileCreator(
            object : IDiskStat {
                override fun getRemainingSpace(path: File): Long = Long.MAX_VALUE
            },
            useSparseFile = { true },
        ),
        downloaderRegistry = DownloaderRegistry().apply { add(HttpDownloader(lazy { client })) },
        downloadDataFolder = folder.resolve("parts-$name"),
    )

    suspend fun download(name: String, server: FakeFtpServer, whileReceiving: suspend (DownloadManager, Long) -> Unit) {
        val manager = createManager(name)
        try {
            manager.boot()
            val item = HttpDownloadItem(
                link = "ftp://ftp.test:${server.port}/$name", id = -1, folder = folder.path, name = name,
            )
            val id = manager.addDownload(NewDownloadItemProps(item, null, OnDuplicateStrategy.Abort, EmptyContext))
            manager.resume(id, EmptyContext)
            whileReceiving(manager, id)
            eventually(20.seconds) {
                manager.getDownloadList().single().status shouldBe DownloadStatus.Completed
            }
            folder.resolve(name).readBytes().contentEquals(content) shouldBe true
        } finally {
            manager.scope.cancel()
        }
    }

    fun FakeFtpServer.offsets() = commands.toList().filter { it.startsWith("REST") }.toSet() - "REST 0" - "REST 1"

    test("a file is received with several connections") {
        FakeFtpServer(mapOf("several" to content)).use { server ->
            download("several", server) { _, _ -> }
            server.offsets().size shouldBeGreaterThanOrEqual CONNECTIONS - 1
        }
    }

    test("a paused file continues where it was") {
        FakeFtpServer(mapOf("paused" to content), pauseBetweenBlocks = 10).use { server ->
            download("paused", server) { manager, id ->
                eventually(10.seconds) {
                    server.offsets().size shouldBeGreaterThanOrEqual CONNECTIONS - 1
                    // without this, the pause can come before the first byte: the same offsets would be asked again
                    manager.downloadJobs.single().getDownloadedSize() shouldBeGreaterThan 0
                }
                manager.pause(id)
                val offsetsBefore = server.offsets()
                manager.resume(id, EmptyContext)
                eventually(10.seconds) { (server.offsets() - offsetsBefore).isNotEmpty() shouldBe true }
            }
        }
    }

    test("a server which only accepts some connections still gives the file") {
        FakeFtpServer(mapOf("busy" to content), maxConnections = 2, pauseBetweenBlocks = 1).use { server ->
            download("busy", server) { _, _ -> }
        }
    }

    test("a server which can't resume gives the file with a single connection") {
        FakeFtpServer(mapOf("simple" to content), supportsRestart = false).use { server ->
            download("simple", server) { _, _ -> }
            server.commands.count { it.startsWith("RETR") } shouldBe 1
        }
    }
})
