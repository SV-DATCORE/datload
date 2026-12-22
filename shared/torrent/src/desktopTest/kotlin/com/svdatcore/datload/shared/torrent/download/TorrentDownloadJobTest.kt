package com.svdatcore.datload.shared.torrent.download

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.downloader.DownloadSettings
import com.svdatcore.core.downloader.DownloaderRegistry
import com.svdatcore.core.downloader.NewDownloadItemProps
import com.svdatcore.core.downloader.db.MemoryDownloadListDB
import com.svdatcore.core.downloader.db.MemoryDownloadPartStatesDB
import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.EmptyContext
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.core.downloader.exception.NoSpaceInStorageException
import com.svdatcore.core.downloader.exception.TooManyErrorException
import com.svdatcore.core.downloader.queue.ManualDownloadQueue
import com.svdatcore.core.downloader.utils.EmptyFileCreator
import com.svdatcore.core.downloader.utils.IDiskStat
import com.svdatcore.core.downloader.utils.OnDuplicateStrategy
import com.svdatcore.datload.shared.torrent.HASH
import com.svdatcore.datload.shared.torrent.MAGNET
import com.svdatcore.datload.shared.torrent.TestFolders
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import com.svdatcore.datload.shared.torrent.album
import com.svdatcore.datload.shared.torrent.download.FakeTorrentEngine.Companion.complete
import com.svdatcore.datload.shared.torrent.download.FakeTorrentEngine.Companion.hang
import com.svdatcore.datload.shared.torrent.engine.TorrentNetwork
import com.svdatcore.datload.shared.torrent.engine.TorrentProgress
import com.svdatcore.datload.shared.torrent.engine.libtorrent.LibtorrentEngine
import com.svdatcore.datload.shared.torrent.engine.libtorrent.TestSeeder
import com.svdatcore.datload.shared.torrent.metadata.TorrentFileClient
import com.svdatcore.datload.shared.torrent.metadata.TorrentSource
import com.svdatcore.datload.shared.torrent.relativeFiles
import com.svdatcore.datload.shared.torrent.singleFile
import com.svdatcore.datload.shared.torrent.testWebClient
import com.svdatcore.datload.shared.torrent.torrentOf
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveAtLeastSize
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer

private val ALBUM_FILES = listOf("Album/1.mp3", "Album/covers/front.jpg", "Album/covers/large/back.jpg")
private val testFolders = TestFolders()

private class Bench(
    val engine: FakeTorrentEngine = FakeTorrentEngine(),
    maxRetries: Int = 0,
    val root: File = testFolders.create(),
    val list: MemoryDownloadListDB = MemoryDownloadListDB(),
    freeSpace: Long? = null,
    retryDelay: Duration = 10.milliseconds,
) {
    val source = TorrentSource(engine, TorrentFileClient(lazy { testWebClient() }))
    val output = root.resolve("out").apply { mkdirs() }
    val data = root.resolve("data")
    val finishedFiles = CopyOnWriteArrayList<File>()
    val manager = DownloadManager(
        dlListDb = list,
        partListDb = MemoryDownloadPartStatesDB(),
        settings = DownloadSettings(maxDownloadRetryCount = maxRetries),
        emptyFileCreator = EmptyFileCreator(
            object : IDiskStat {
                override fun getRemainingSpace(path: File) = Long.MAX_VALUE
            },
            useSparseFile = { false },
        ),
        downloaderRegistry = DownloaderRegistry().apply {
            add(TorrentDownloader(TorrentJobTools(engine, source, retryDelay, TorrentRequirements { freeSpace })))
        },
        downloadDataFolder = data,
        finishFile = finishedFiles::add,
    )

    suspend fun add(
        name: String = "Album",
        link: String = MAGNET,
        selectedFiles: List<Int>? = null,
        speedLimit: Long = 0,
    ): Long {
        val item = TorrentDownloadItem(
            id = -1, folder = output.path, name = name, link = link, dateAdded = 0,
            selectedFiles = selectedFiles, speedLimit = speedLimit,
        )
        return manager.addDownload(NewDownloadItemProps(item, null, OnDuplicateStrategy.AddNumbered, EmptyContext))
    }

    suspend fun item(id: Long) = list.getById(id) as TorrentDownloadItem
    fun status(id: Long) = manager.getJobStatusOf(id)
    fun job(id: Long) = manager.downloadJobs.first { it.id == id } as TorrentDownloadJob
    fun work(id: Long) = data.resolve(id.toString())

    suspend fun waitUntilCompleted(id: Long) = eventually(5.seconds) {
        item(id).status shouldBe DownloadStatus.Completed
        status(id) shouldBe null
    }

    suspend fun delete(id: Long) = manager.deleteDownload(id, { true })
}

private fun nobodyThere(): Nothing = throw TorrentException(TorrentFailure.NO_PEERS, "no peers")

class TorrentDownloadJobTest : FunSpec({
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    afterSpec {
        scope.cancel()
        testFolders.deleteAll()
    }

    test("downloads a folder where the user wants it") {
        val bench = Bench()
        val id = bench.add()
        bench.manager.resume(id)
        bench.waitUntilCompleted(id)
        bench.output.relativeFiles() shouldBe ALBUM_FILES
        bench.item(id).contentLength shouldBe 60
        bench.engine.transfers.single().magnet shouldBe MAGNET
        bench.finishedFiles.map { it.relativeTo(bench.output).invariantSeparatorsPath }.sorted() shouldBe ALBUM_FILES
    }

    test("takes the name of the torrent when the download was added without it") {
        val bench = Bench(FakeTorrentEngine(torrentOf(album(name = "Real name"))))
        val named = bench.add(name = "Album")
        val chosen = bench.add(name = "My music", link = "magnet:?xt=urn:btih:${"a".repeat(40)}&dn=x")
        listOf(named, chosen).forEach { bench.manager.resume(it); bench.waitUntilCompleted(it) }
        bench.item(named).name shouldBe "Real name"
        bench.item(chosen).name shouldBe "My music"
        bench.output.list()!!.sorted() shouldBe listOf("My music", "Real name")
    }

    test("never writes in a folder that was already there") {
        val bench = Bench()
        val id = bench.add()
        bench.output.resolve("Album/mine.txt").apply { parentFile.mkdirs() }.writeText("precious")
        bench.manager.resume(id)
        bench.waitUntilCompleted(id)
        bench.item(id).name shouldBe "Album_1"
        bench.output.resolve("Album").relativeFiles() shouldBe listOf("mine.txt")
        bench.delete(id)
        bench.output.relativeFiles() shouldBe listOf("Album/mine.txt")
    }

    test("two torrents with the same name that start together get two folders") {
        val bench = Bench()
        val ids = List(4) { bench.add(name = "Album", link = "magnet:?xt=urn:btih:${"$it".repeat(40)}&dn=Album") }
        ids.forEach { id -> bench.manager.updateDownloadItem(id, null) { it.name = "Album" } }
        coroutineScope { ids.forEach { launch(Dispatchers.Default) { bench.manager.resume(it) } } }
        ids.forEach { bench.waitUntilCompleted(it) }
        bench.output.list()!!.size shouldBe 4
    }

    test("pausing waits for the engine, resuming continues in the same folder") {
        val engine = FakeTorrentEngine(onDownload = { hang(it) })
        val bench = Bench(engine)
        val id = bench.add()
        bench.manager.resume(id)
        eventually(2.seconds) { bench.status(id) shouldBe DownloadJobStatus.Downloading }
        bench.job(id).peers.value shouldBe 2
        bench.job(id).getDownloadedSize() shouldBe 25
        bench.manager.pause(id)
        engine.stopped shouldHaveSize 1
        bench.item(id).status shouldBe DownloadStatus.Paused
        bench.job(id).peers.value shouldBe 0

        engine.onDownload = { complete(it) }
        bench.manager.resume(id)
        bench.waitUntilCompleted(id)
        engine.transfers.map { it.output }.distinct() shouldBe listOf(bench.output.resolve("Album"))
        // the content was found the first time
        engine.fetched shouldHaveSize 1
    }

    test("a paused download is found again after the app was closed") {
        val bench = Bench(FakeTorrentEngine(onDownload = { hang(it) }))
        val id = bench.add()
        bench.manager.resume(id)
        eventually(2.seconds) { bench.job(id).getDownloadedSize() shouldBe 25 }
        bench.manager.pause(id)

        val next = Bench(root = bench.root, list = bench.list)
        next.manager.boot()
        next.job(id).getDownloadedSize() shouldBe 25
        next.manager.resume(id)
        next.waitUntilCompleted(id)
        next.output.relativeFiles() shouldBe ALBUM_FILES
        next.engine.fetched shouldHaveSize 0
        next.item(id).name shouldBe "Album"
    }

    test("keeps the content the window has found, the .torrent file can then be deleted") {
        val bench = Bench(FakeTorrentEngine(torrentOf(singleFile())))
        val file = bench.root.resolve("ubuntu.torrent").apply { writeText("torrent") }
        bench.source.load(file.path)
        val id = bench.add(name = "ubuntu.iso", link = file.path)
        file.delete()
        val next = Bench(FakeTorrentEngine(torrentOf(singleFile())), root = bench.root, list = bench.list)
        next.manager.boot()
        next.manager.resume(id)
        next.waitUntilCompleted(id)
        next.output.relativeFiles() shouldBe listOf("ubuntu.iso")
        next.engine.transfers.single().magnet shouldBe null
        next.engine.transfers.single().torrent.content.decodeToString() shouldBe "torrent"
    }

    test("only counts the chosen files") {
        val bench = Bench(FakeTorrentEngine(onDownload = {
            // half of the pieces, which are larger than the files
            emit(TorrentProgress(50, 100, peers = 1))
            awaitCancellation()
        }))
        val id = bench.add(selectedFiles = listOf(0, 2))
        bench.manager.resume(id)
        eventually(2.seconds) { bench.job(id).getDownloadedSize() shouldBe 20 }
        bench.item(id).contentLength shouldBe 40
        bench.engine.transfers.single().selection shouldBe listOf(0, 2)
        bench.manager.pause(id)
    }

    test("shows that the files are being checked") {
        val bench = Bench(FakeTorrentEngine(onDownload = {
            emit(TorrentProgress(30, 60, isChecking = true))
            awaitCancellation()
        }))
        val id = bench.add()
        launch { bench.manager.resume(id) }
        eventually(2.seconds) { bench.status(id) shouldBe DownloadJobStatus.PreparingFile(50) }
        bench.manager.pause(id)
    }

    test("deleting a download deletes its files, and only them") {
        val bench = Bench()
        val id = bench.add()
        bench.manager.resume(id)
        bench.waitUntilCompleted(id)
        bench.output.resolve("Album/covers/mine.txt").writeText("precious")
        bench.output.resolve("Album/.$HASH.parts").writeText("pieces")
        val metadata = TorrentWorkFolder.of(bench.manager, id).readMetadata()
        val files = TorrentOutput(bench.output.resolve("Album"), metadata).getFiles().orEmpty()
        files.map { it.relativeTo(bench.output).invariantSeparatorsPath }.sorted() shouldBe ALBUM_FILES
        bench.delete(id)
        bench.output.relativeFiles() shouldBe listOf("Album/covers/mine.txt")
        bench.output.resolve("Album/covers/large").exists() shouldBe false
        bench.work(id).exists() shouldBe false
    }

    test("deleting an unfinished download leaves nothing") {
        val bench = Bench(FakeTorrentEngine(onDownload = { hang(it) }))
        val id = bench.add()
        bench.manager.resume(id)
        bench.delete(id)
        bench.output.list()!!.toList() shouldBe emptyList()
        bench.work(id).exists() shouldBe false
    }

    test("deleting a download that has not started leaves the file that has the same name") {
        val bench = Bench(FakeTorrentEngine(torrentOf(singleFile())))
        val id = bench.add(name = "ubuntu.iso")
        bench.output.resolve("ubuntu.iso").writeText("precious")
        bench.delete(id)
        bench.output.resolve("ubuntu.iso").readText() shouldBe "precious"
    }

    test("starting again from the beginning replaces the files") {
        val bench = Bench()
        val id = bench.add()
        bench.manager.resume(id)
        bench.waitUntilCompleted(id)
        bench.manager.reset(id)
        bench.output.list()!!.toList() shouldBe emptyList()
        bench.item(id).status shouldBe DownloadStatus.Added
        bench.manager.resume(id)
        bench.waitUntilCompleted(id)
        bench.output.relativeFiles() shouldBe ALBUM_FILES
    }

    test("a finished torrent whose link is changed gives the files of the new link when it starts again") {
        val bench = Bench()
        val id = bench.add()
        bench.manager.resume(id)
        bench.waitUntilCompleted(id)
        val otherLink = "magnet:?xt=urn:btih:${"b".repeat(40)}"
        bench.manager.updateDownloadItem(id, null) { it.link = otherLink }
        // they are finished: they belong to the user until then
        bench.output.relativeFiles() shouldBe ALBUM_FILES

        bench.engine.torrent = torrentOf(album(name = "Second"))
        bench.manager.reset(id)
        bench.output.list()!!.toList() shouldBe emptyList()
        bench.item(id).name shouldBe "Torrent bbbbbbbb"
        bench.manager.resume(id)
        bench.waitUntilCompleted(id)
        bench.engine.fetched.toList() shouldBe listOf(MAGNET, otherLink)
        bench.engine.transfers.last().magnet shouldBe otherLink
        bench.output.list()!!.toList() shouldBe listOf("Second")
    }

    test("a download that is moved takes its files with it, finished or not") {
        val bench = Bench(FakeTorrentEngine(onDownload = { hang(it) }))
        val id = bench.add()
        bench.manager.resume(id)
        eventually(2.seconds) { bench.job(id).getDownloadedSize() shouldBe 25 }
        val other = bench.root.resolve("other")
        bench.engine.onDownload = { complete(it) }
        bench.manager.updateDownloadItem(id, null) { it.folder = other.path; it.name = "Renamed" }
        bench.waitUntilCompleted(id)
        bench.output.list()!!.toList() shouldBe emptyList()
        other.relativeFiles() shouldBe ALBUM_FILES.map { it.replace("Album/", "Renamed/") }
        bench.engine.transfers.last().output shouldBe other.resolve("Renamed")

        bench.manager.updateDownloadItem(id, null) { it.folder = bench.output.path }
        bench.output.resolve("Renamed").isDirectory shouldBe true
        other.list()!!.toList() shouldBe emptyList()
    }

    test("another tracker for the same torrent keeps what was received, another torrent does not") {
        val bench = Bench(FakeTorrentEngine(onDownload = { hang(it) }))
        val id = bench.add()
        bench.manager.resume(id)
        eventually(2.seconds) { bench.job(id).getDownloadedSize() shouldBe 25 }
        bench.manager.pause(id)
        bench.manager.updateDownloadItem(id, null) { it.link = "$MAGNET&tr=udp%3A%2F%2Fa" }
        bench.job(id).getDownloadedSize() shouldBe 25
        bench.output.relativeFiles() shouldBe ALBUM_FILES

        bench.manager.updateDownloadItem(id, null) { it.link = "magnet:?xt=urn:btih:${"b".repeat(40)}" }
        bench.job(id).getDownloadedSize() shouldBe 0
        bench.item(id).contentLength shouldBe IDownloadItem.LENGTH_UNKNOWN
        bench.output.list()!!.toList() shouldBe emptyList()
    }

    test("another torrent in another folder leaves nothing of the first one, not even its name") {
        val bench = Bench(FakeTorrentEngine(onDownload = { hang(it) }))
        val id = bench.add()
        bench.manager.resume(id)
        eventually(2.seconds) { bench.job(id).getDownloadedSize() shouldBe 25 }
        bench.manager.pause(id)
        val other = bench.root.resolve("other").apply { mkdirs() }
        bench.manager.updateDownloadItem(id, null) {
            it.link = "magnet:?xt=urn:btih:${"b".repeat(40)}"
            it.folder = other.path
        }
        bench.output.list()!!.toList() shouldBe emptyList()
        other.list()!!.toList() shouldBe emptyList()
        bench.item(id).name shouldBe "Torrent bbbbbbbb"

        bench.engine.torrent = torrentOf(album(name = "Second"))
        bench.engine.onDownload = { complete(it) }
        bench.manager.resume(id)
        bench.waitUntilCompleted(id)
        other.list()!!.toList() shouldBe listOf("Second")
    }

    test("another torrent keeps the name that the user has chosen") {
        val bench = Bench(FakeTorrentEngine(onDownload = { hang(it) }))
        val id = bench.add(name = "My music")
        bench.manager.resume(id)
        eventually(2.seconds) { bench.job(id).getDownloadedSize() shouldBe 25 }
        bench.manager.pause(id)
        bench.manager.updateDownloadItem(id, null) { it.link = "magnet:?xt=urn:btih:${"b".repeat(40)}" }
        bench.item(id).name shouldBe "My music"
        bench.manager.updateDownloadItem(id, null) {
            it.link = "magnet:?xt=urn:btih:${"c".repeat(40)}"
            it.name = "My films"
        }
        bench.item(id).name shouldBe "My films"
    }

    test("keeps the content of a .torrent file as soon as it is added, even before the window has read it") {
        val bench = Bench(FakeTorrentEngine(torrentOf(singleFile())))
        val file = bench.root.resolve("ubuntu.torrent").apply { writeText("torrent") }
        val id = bench.add(name = "ubuntu.iso", link = file.path)
        file.delete()
        bench.manager.resume(id)
        bench.waitUntilCompleted(id)
        bench.output.relativeFiles() shouldBe listOf("ubuntu.iso")
    }

    test("retries a peer timeout after metadata without changing the destination") {
        var attempts = 0
        val bench = Bench(FakeTorrentEngine(onDownload = { transfer ->
            emit(TorrentProgress(0, 60))
            if (++attempts == 1) throw TorrentException(TorrentFailure.NO_PEERS, "no peers")
            complete(transfer)
        }), maxRetries = 1)
        val id = bench.add()
        bench.manager.resume(id)
        bench.waitUntilCompleted(id)
        bench.engine.fetched.toList() shouldBe listOf(MAGNET)
        bench.engine.transfers shouldHaveSize 2
        bench.engine.transfers.first().output shouldBe bench.engine.transfers.last().output
    }

    test("waits for somebody who has the torrent, however many times it takes") {
        var attempts = 0
        val bench = Bench(FakeTorrentEngine(onDownload = { transfer ->
            emit(TorrentProgress(0, 60))
            if (++attempts < 6) nobodyThere()
            complete(transfer)
        }), maxRetries = 1)
        val id = bench.add()
        bench.manager.resume(id)
        bench.waitUntilCompleted(id)
        bench.engine.transfers shouldHaveSize 6
        bench.engine.fetched shouldHaveSize 1
    }

    test("a source that was away is found when it comes back") {
        val file = testFolders.create().resolve("film.mkv").apply { writeBytes(Random(5).nextBytes(1_000_000)) }
        val network = TorrentNetwork("test", listenOn = "127.0.0.1:0", findsPeers = false)
        val real = LibtorrentEngine(network, scope, testFolders.create(), peerTimeout = 3.seconds, idleTime = 0.seconds)
        val away = TestSeeder(file).also { it.close() }
        val bench = Bench(FakeTorrentEngine(real.read(away.content), onDownload = { emitAll(real.download(it)) }))
        val id = bench.add(name = "film.mkv", link = away.magnet)
        bench.manager.resume(id)
        eventually(30.seconds) { bench.engine.stopped shouldHaveAtLeastSize 1 }
        TestSeeder(file, away.port).use {
            eventually(60.seconds) { bench.item(id).status shouldBe DownloadStatus.Completed }
        }
        bench.output.resolve("film.mkv").readBytes() contentEquals file.readBytes() shouldBe true
    }

    test("a torrent that waits for a source leaves its place to the next one, and takes it back later") {
        val source = CompletableDeferred<Unit>()
        var searches = 0
        val rare = "magnet:?xt=urn:btih:${"a".repeat(40)}&dn=rare"
        val bench = Bench(FakeTorrentEngine(onDownload = { transfer ->
            emit(TorrentProgress(0, 60, isChecking = true))
            emit(TorrentProgress(0, 60))
            if (transfer.magnet == rare) {
                if (++searches < 3) nobodyThere()
                // looking for somebody lasts longer than the start of the next torrent
                source.await()
            }
            complete(transfer)
        }))
        val queue = ManualDownloadQueue(bench.manager, scope).apply { boot(); setMaxConcurrent(1) }
        val waiting = bench.add(name = "rare", link = rare)
        val next = bench.add()
        queue.resume(waiting)
        queue.resume(next)
        bench.waitUntilCompleted(next)
        bench.status(waiting).shouldBeInstanceOf<DownloadJobStatus.IsActive>()
        source.complete(Unit)
        bench.waitUntilCompleted(waiting)
    }

    test("the torrents of a website that wait do not keep its other files waiting") {
        MockWebServer().use { website ->
            repeat(4) { website.enqueue(MockResponse.Builder().body("torrent").build()) }
            website.start()
            val bench = Bench(FakeTorrentEngine(onDownload = { if (it.output.name == "Common") complete(it) else nobodyThere() }))
            val queue = ManualDownloadQueue(bench.manager, scope).apply { boot(); setMaxConcurrent(3) }
            val ids = listOf("Rare 1", "Rare 2", "Rare 3", "Common").mapIndexed { index, name ->
                bench.add(name = name, link = website.url("/$index.torrent").toString())
            }
            ids.forEach(queue::resume)
            bench.waitUntilCompleted(ids.last())
            eventually(5.seconds) { ids.take(3).count { bench.item(it).status == DownloadStatus.Error } shouldBe 1 }
            ids.forEach { bench.manager.pause(it) }
        }
    }

    test("pausing and deleting a torrent that waits for a source is immediate") {
        val bench = Bench(FakeTorrentEngine(onDownload = { nobodyThere() }), retryDelay = 1.hours)
        val id = bench.add()
        repeat(2) { attempt ->
            // it would wait for the first pieces
            scope.launch { bench.manager.resume(id) }
            eventually(5.seconds) { bench.status(id).shouldBeInstanceOf<DownloadJobStatus.Retrying>() }
            bench.engine.transfers shouldHaveSize attempt + 1
            withTimeout(5.seconds) { bench.manager.pause(id) }
            bench.item(id).status shouldBe DownloadStatus.Paused
        }
        scope.launch { bench.manager.resume(id) }
        eventually(5.seconds) { bench.status(id).shouldBeInstanceOf<DownloadJobStatus.Retrying>() }
        withTimeout(5.seconds) { bench.delete(id) }
        bench.status(id) shouldBe null
        bench.work(id).exists() shouldBe false
    }

    test("another error during the wait gets its own retries, then stops the download") {
        var attempts = 0
        val bench = Bench(FakeTorrentEngine(onDownload = {
            if (++attempts <= 3) nobodyThere()
            throw TorrentException(TorrentFailure.DISK_ERROR, "disk")
        }), maxRetries = 1)
        val id = bench.add()
        bench.manager.resume(id)
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Error }
        attempts shouldBe 5
    }

    test("a disk that refuses the size already received does not stop the torrent") {
        val bench = Bench(FakeTorrentEngine(onDownload = { transfer ->
            emit(TorrentProgress(25, 60, peers = 1))
            complete(transfer)
        }))
        val id = bench.add()
        // a folder takes the place of the file that is written first
        bench.work(id).resolve("received.tmp").mkdirs()
        bench.manager.resume(id)
        bench.waitUntilCompleted(id)
        bench.engine.transfers shouldHaveSize 1
    }

    test("the size already received is not written at each progress") {
        val written = mutableSetOf<String?>()
        lateinit var file: File
        val bench = Bench(FakeTorrentEngine(onDownload = { transfer ->
            repeat(50) {
                emit(TorrentProgress(it + 1L, 60, peers = 1))
                written += file.takeIf { it.exists() }?.readText()
            }
            hang(transfer, received = 55)
        }))
        val id = bench.add()
        file = bench.work(id).resolve("received")
        bench.manager.resume(id)
        eventually(5.seconds) { bench.job(id).getDownloadedSize() shouldBe 55 }
        bench.manager.pause(id)
        written.size shouldBeLessThan 10
        file.readText() shouldBe "55"
    }

    test("deletes the files under the names they have now, even when an older version gave them other ones") {
        val bench = Bench(FakeTorrentEngine(onDownload = { hang(it) }))
        val id = bench.add()
        bench.manager.resume(id)
        eventually(2.seconds) { bench.job(id).getDownloadedSize() shouldBe 25 }
        bench.manager.pause(id)
        bench.job(id).getDestination().deleteOutputFile()

        val files = album().files.map { it.copy(path = it.path.replace("1.mp3", "1_1.mp3")) }
        bench.engine.torrent = torrentOf(album().copy(files = files))
        bench.engine.onDownload = { complete(it) }
        bench.manager.resume(id)
        bench.waitUntilCompleted(id)
        bench.output.resolve("Album/1_1.mp3").exists() shouldBe true
        bench.delete(id)
        bench.output.list()!!.toList() shouldBe emptyList()
    }

    test("tries again when nobody answers, then says why it stops") {
        var calls = 0
        val bench = Bench(
            FakeTorrentEngine(onFetch = {
                calls++
                throw TorrentException(TorrentFailure.NO_PEERS, "nobody")
            }),
            maxRetries = 2,
        )
        val id = bench.add()
        bench.manager.resume(id)
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Error }
        calls shouldBe 3
        val reason = bench.status(id).shouldBeInstanceOf<DownloadJobStatus.Canceled>().e
        val cause = reason.shouldBeInstanceOf<TooManyErrorException>().findActualDownloadErrorCause()
        cause.shouldBeInstanceOf<TorrentException>().failure shouldBe TorrentFailure.NO_PEERS
    }

    test("does not insist when trying again is useless") {
        val bench = Bench(
            FakeTorrentEngine(onDownload = { throw TorrentException(TorrentFailure.DISK_FULL, "full") }),
            maxRetries = 5,
        )
        val id = bench.add()
        bench.manager.resume(id)
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Error }
        bench.engine.transfers shouldHaveSize 1
        bench.status(id).shouldBeInstanceOf<DownloadJobStatus.Canceled>().e.shouldBeInstanceOf<TorrentException>()
    }

    test("says before starting that the disk is too small") {
        val bench = Bench(freeSpace = 59)
        val id = bench.add()
        bench.manager.resume(id)
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Error }
        bench.status(id).shouldBeInstanceOf<DownloadJobStatus.Canceled>().e
            .shouldBeInstanceOf<NoSpaceInStorageException>()
        bench.engine.transfers shouldHaveSize 0

        val enough = Bench(freeSpace = 60)
        enough.add().let { enough.manager.resume(it); enough.waitUntilCompleted(it) }
    }

    test("the speed limit changes without starting again") {
        val bench = Bench(FakeTorrentEngine(onDownload = { hang(it) }))
        val id = bench.add(speedLimit = 1000)
        bench.manager.resume(id)
        bench.engine.transfers.single().speedLimit.first() shouldBe 1000
        bench.manager.updateDownloadItem(id, null) { it.speedLimit = 50 }
        bench.engine.transfers.single().speedLimit.first() shouldBe 50
        bench.status(id) shouldBe DownloadJobStatus.Downloading
        bench.item(id).startTime shouldNotBe null
        bench.manager.pause(id)
    }
})
