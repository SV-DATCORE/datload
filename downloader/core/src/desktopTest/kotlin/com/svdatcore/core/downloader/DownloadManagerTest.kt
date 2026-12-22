package com.svdatcore.core.downloader

import com.svdatcore.core.downloader.db.IDownloadListDb
import com.svdatcore.core.downloader.db.MemoryDownloadListDB
import com.svdatcore.core.downloader.db.MemoryDownloadPartStatesDB
import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.EmptyContext
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.core.downloader.downloaditem.hls.testClient
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadItem
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloader
import com.svdatcore.core.downloader.downloaditem.http.RangeServer
import com.svdatcore.core.downloader.utils.EmptyFileCreator
import com.svdatcore.core.downloader.utils.IDiskStat
import com.svdatcore.core.downloader.utils.OnDuplicateStrategy
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds

class DownloadManagerTest : FunSpec({
    val folder = tempdir()

    suspend fun withManager(db: IDownloadListDb, block: suspend (manager: DownloadManager) -> Unit) {
        val manager = DownloadManager(
            dlListDb = db,
            partListDb = MemoryDownloadPartStatesDB(),
            settings = DownloadSettings(),
            emptyFileCreator = EmptyFileCreator(
                object : IDiskStat {
                    override fun getRemainingSpace(path: File): Long = Long.MAX_VALUE
                },
                useSparseFile = { false },
            ),
            downloaderRegistry = DownloaderRegistry().apply { add(HttpDownloader(lazy { testClient })) },
            downloadDataFolder = folder.resolve("parts"),
        )
        try {
            manager.boot()
            block(manager)
        } finally {
            manager.scope.cancel()
        }
    }

    test("two actions on a completed download at the same time share its job") {
        val completed = HttpDownloadItem(
            link = "http://localhost/a", id = 1, folder = folder.path, name = "a", status = DownloadStatus.Completed,
        )
        val memory = MemoryDownloadListDB().also { it.add(completed) }
        val readings = AtomicInteger()
        val bothHaveRead = CompletableDeferred<Unit>()
        val db = object : IDownloadListDb by memory {
            override suspend fun getById(id: Long): IDownloadItem? {
                if (readings.incrementAndGet() == 2) bothHaveRead.complete(Unit)
                bothHaveRead.await()
                return memory.getById(id)
            }
        }

        withManager(db) { manager ->
            coroutineScope {
                repeat(2) { launch(Dispatchers.Default) { manager.reset(1) } }
            }

            manager.downloadJobs.size shouldBe 1
        }
    }

    test("a download whose file is being prepared is stopped with the other ones") {
        val server = MockWebServer().also {
            it.dispatcher = RangeServer(ByteArray(4 * 1024 * 1024)) { _, _, response ->
                response.onResponseBody(SocketEffect.Stall)
            }
            it.start()
        }
        withManager(MemoryDownloadListDB()) { manager ->
            val id = manager.addDownload(
                NewDownloadItemProps(
                    downloadItem = HttpDownloadItem(
                        link = server.url("/prepared").toString(), id = -1, folder = folder.path, name = "prepared",
                    ),
                    extraConfig = null,
                    onDuplicateStrategy = OnDuplicateStrategy.Abort,
                    context = EmptyContext,
                )
            )
            val isPreparing = CompletableDeferred<Unit>()
            val canGoOn = CountDownLatch(1)
            manager.scope.launch(Dispatchers.Unconfined) {
                manager.downloadJobs.single().status.first { it is DownloadJobStatus.PreparingFile }
                isPreparing.complete(Unit)
                // this is the thread which prepares the file
                canGoOn.await(10, TimeUnit.SECONDS)
            }
            manager.scope.launch { manager.resume(id) }
            isPreparing.await()

            val stop = manager.scope.launch(start = CoroutineStart.UNDISPATCHED) { manager.stopAll() }
            delay(300.milliseconds)
            canGoOn.countDown()
            stop.join()

            manager.getDownloadList().single().status shouldBe DownloadStatus.Paused
        }
        server.close()
    }
})
