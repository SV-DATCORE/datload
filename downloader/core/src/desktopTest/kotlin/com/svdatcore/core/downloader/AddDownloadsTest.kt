package com.svdatcore.core.downloader

import com.svdatcore.core.downloader.db.IDownloadListDb
import com.svdatcore.core.downloader.db.MemoryDownloadListDB
import com.svdatcore.core.downloader.db.MemoryDownloadPartStatesDB
import com.svdatcore.core.downloader.downloaditem.EmptyContext
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.core.downloader.downloaditem.hls.testClient
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadItem
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloader
import com.svdatcore.core.downloader.utils.EmptyFileCreator
import com.svdatcore.core.downloader.utils.IDiskStat
import com.svdatcore.core.downloader.utils.OnDuplicateStrategy
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.cancel
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

private class CountingListDb(private val db: IDownloadListDb = MemoryDownloadListDB()) : IDownloadListDb by db {
    val reads = AtomicInteger()
    override suspend fun getAll(): List<IDownloadItem> {
        reads.incrementAndGet()
        return db.getAll()
    }
}

class AddDownloadsTest : FunSpec({
    val folder = tempdir()

    suspend fun withManager(block: suspend (manager: DownloadManager, db: CountingListDb) -> Unit) {
        val db = CountingListDb()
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
            block(manager, db)
        } finally {
            manager.scope.cancel()
        }
    }

    fun newDownload(name: String, strategy: OnDuplicateStrategy = OnDuplicateStrategy.AddNumbered) =
        NewDownloadItemProps(
            downloadItem = HttpDownloadItem(link = "http://localhost/$name", id = -1, folder = folder.path, name = name),
            extraConfig = null,
            onDuplicateStrategy = strategy,
            context = EmptyContext,
        )

    suspend fun DownloadManager.names() = getDownloadList().map { it.name }

    test("the history is read once for the whole list") {
        withManager { manager, db ->
            val ids = manager.addDownloads(List(50) { newDownload("file$it") })

            db.reads.get() shouldBe 1
            ids.distinct().size shouldBe 50
            manager.names() shouldContainExactlyInAnyOrder List(50) { "file$it" }
        }
    }

    test("links of the same list which have the same name don't share a file") {
        withManager { manager, _ ->
            manager.addDownload(newDownload("a.txt"))
            manager.addDownloads(List(2) { newDownload("a.txt") })

            manager.names().distinct().size shouldBe 3
        }
    }

    test("a new download can take the place of the old one") {
        withManager { manager, _ ->
            val (first) = manager.addDownloads(listOf(newDownload("a.txt"), newDownload("b.txt")))
            val ids = manager.addDownloads(
                listOf(newDownload("a.txt", OnDuplicateStrategy.OverrideDownload), newDownload("c.txt"))
            )

            manager.names() shouldContainExactlyInAnyOrder listOf("a.txt", "b.txt", "c.txt")
            (first in ids) shouldBe false
        }
    }

    test("a duplicate can be refused") {
        withManager { manager, _ ->
            manager.addDownload(newDownload("a.txt"))
            shouldThrow<IllegalStateException> {
                manager.addDownload(newDownload("a.txt", OnDuplicateStrategy.Abort))
            }
            manager.names() shouldContainExactly listOf("a.txt")
            manager.addDownloads(emptyList()) shouldBe emptyList()
        }
    }
})
