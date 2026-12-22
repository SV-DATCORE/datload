package com.svdatcore.datload.desktop.youtube.download

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.downloader.DownloadSettings
import com.svdatcore.core.downloader.DownloaderRegistry
import com.svdatcore.core.downloader.NewDownloadItemProps
import com.svdatcore.core.downloader.db.MemoryDownloadListDB
import com.svdatcore.core.downloader.db.MemoryDownloadPartStatesDB
import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.EmptyContext
import com.svdatcore.core.downloader.exception.TooManyErrorException
import com.svdatcore.core.downloader.utils.EmptyFileCreator
import com.svdatcore.core.downloader.utils.IDiskStat
import com.svdatcore.core.downloader.utils.OnDuplicateStrategy
import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import com.svdatcore.datload.desktop.youtube.download.FakeEngine.Companion.hang
import com.svdatcore.datload.desktop.youtube.download.FakeEngine.Companion.succeed
import com.svdatcore.datload.desktop.youtube.format.AudioCodec
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.desktop.youtube.videoInfo
import com.svdatcore.datload.desktop.youtube.ytdlp.YouTubeDownloadEvent
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val LINK = "https://www.youtube.com/watch?v=aqz-KE-bpKQ"
private const val PLACEHOLDER = "YouTube aqz-KE-bpKQ.mp4"

private class Bench(
    val engine: FakeEngine,
    maxRetries: Int = 0,
    val root: File = newFolder(),
    settleTime: Duration = 20.milliseconds,
    delivery: FileDelivery = FileDelivery(),
) {
    val globalLimit = MutableStateFlow(0L)
    val list = MemoryDownloadListDB()
    val output = root.resolve("out").apply { mkdirs() }
    val data = root.resolve("data")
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
            add(YouTubeDownloader(engine, SpeedLimits(globalLimit, settleTime), retryDelay = 10.milliseconds, delivery))
        },
        downloadDataFolder = data,
    )

    suspend fun add(
        name: String = "video.mp4",
        format: YouTubeFormat = YouTubeFormat.default,
        speedLimit: Long = 0,
    ): Long {
        val item = YouTubeDownloadItem(
            id = -1, folder = output.path, name = name, link = LINK, dateAdded = 0, format = format, speedLimit = speedLimit,
        )
        return manager.addDownload(NewDownloadItemProps(item, null, OnDuplicateStrategy.AddNumbered, EmptyContext))
    }

    suspend fun item(id: Long) = list.getById(id) as YouTubeDownloadItem
    fun status(id: Long) = manager.getJobStatusOf(id)
    fun job(id: Long) = manager.downloadJobs.first { it.id == id }
    fun work(id: Long) = data.resolve(id.toString())

    companion object {
        private val folders = CopyOnWriteArrayList<File>()
        fun newFolder(): File = Files.createTempDirectory("datload-youtube").toFile().also { folders += it }
        fun deleteFolders() = folders.forEach { it.deleteRecursively() }
    }
}

private fun slowDelivery(isSlow: () -> Boolean = { true }) = FileDelivery(
    isSameDisk = { _, _ -> false },
    copy = { source, destination ->
        source.copyTo(destination)
        if (isSlow()) awaitCancellation()
    },
)

class YouTubeDownloadJobTest : FunSpec({
    afterSpec { Bench.deleteFolders() }

    test("downloads into its work folder then moves the file where the user wants it") {
        val bench = Bench(FakeEngine())
        val id = bench.add()
        bench.manager.resume(id)
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Completed }
        bench.output.resolve("video.mp4").readText() shouldBe "media"
        bench.item(id).contentLength shouldBe 5
        eventually(2.seconds) { bench.work(id).exists() shouldBe false }
    }

    test("a converted file does not change what was received") {
        listOf(2, 50).forEach { finalSize ->
            val bench = Bench(FakeEngine(onDownload = { call ->
                val media = call.workFolder.resolve("media.mp4").apply { writeText("x".repeat(finalSize)) }
                emit(YouTubeDownloadEvent.Transferring(10, 10))
                emit(YouTubeDownloadEvent.Converting)
                emit(YouTubeDownloadEvent.Finished(media))
            }))
            val id = bench.add()
            val job = bench.job(id)
            bench.manager.resume(id)
            eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Completed }
            job.getDownloadedSize() shouldBe finalSize
            job.getReceivedSize() shouldBe 10
        }
    }

    test("takes the title of the video when the download was added without it") {
        val bench = Bench(FakeEngine(info = { videoInfo("Une chanson : live") }))
        val id = bench.add(name = PLACEHOLDER)
        bench.manager.resume(id)
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Completed }
        bench.item(id).name shouldBe "Une chanson live.mp4"
        bench.output.resolve("Une chanson live.mp4").readText() shouldBe "media"
    }

    test("keeps its name rather than taking the one of another file or download") {
        val bench = Bench(FakeEngine(info = { videoInfo("Titre") }))
        bench.output.resolve("Titre.mp4").writeText("other")
        val id = bench.add(name = PLACEHOLDER)
        bench.manager.resume(id)
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Completed }
        bench.output.resolve("Titre.mp4").readText() shouldBe "other"
        bench.output.resolve(PLACEHOLDER).readText() shouldBe "media"

        val second = Bench(FakeEngine(info = { videoInfo("Titre") }))
        second.add(name = "Titre.mp4")
        val late = second.add(name = PLACEHOLDER)
        second.manager.resume(late)
        eventually(5.seconds) { second.item(late).status shouldBe DownloadStatus.Completed }
        second.item(late).name shouldBe PLACEHOLDER
    }

    test("a file that took the name during the download is never replaced") {
        val bench = Bench(FakeEngine())
        val id = bench.add()
        bench.output.resolve("video.mp4").writeText("precious")
        bench.manager.resume(id)
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Completed }
        bench.output.resolve("video.mp4").readText() shouldBe "precious"
        bench.item(id).name shouldBe "video_1.mp4"
        bench.output.resolve("video_1.mp4").readText() shouldBe "media"
    }

    test("a finished download that is started again replaces its own file") {
        val bench = Bench(FakeEngine())
        val id = bench.add()
        bench.manager.resume(id)
        eventually(5.seconds) {
            bench.item(id).status shouldBe DownloadStatus.Completed
            bench.status(id) shouldBe null
        }
        bench.output.resolve("video.mp4").writeText("old")
        bench.manager.reset(id)
        bench.manager.resume(id)
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Completed }
        bench.output.list()!!.toList() shouldBe listOf("video.mp4")
        bench.output.resolve("video.mp4").readText() shouldBe "media"
    }

    test("the same video added twice without its title gives two files") {
        val bench = Bench(FakeEngine(info = { videoInfo("Titre") }))
        val ids = listOf(bench.add(name = PLACEHOLDER), bench.add(name = PLACEHOLDER.replace(".mp4", "_1.mp4")))
        bench.manager.updateDownloadItem(ids[1], null) { it.name = PLACEHOLDER }
        coroutineScope { ids.forEach { launch(Dispatchers.Default) { bench.manager.resume(it) } } }
        eventually(5.seconds) { ids.map { bench.item(it).status }.distinct() shouldBe listOf(DownloadStatus.Completed) }
        bench.output.list()!!.size shouldBe 2
    }

    test("shows the conversion, then nothing is left of the previous file with this name") {
        val bench = Bench(FakeEngine(onDownload = {
            emit(YouTubeDownloadEvent.Transferring(100, 100))
            emit(YouTubeDownloadEvent.Converting)
            awaitCancellation()
        }))
        val id = bench.add()
        bench.manager.resume(id)
        eventually(5.seconds) { bench.status(id) shouldBe DownloadJobStatus.PreparingFile(null) }
        bench.manager.pause(id)
        bench.status(id).shouldBeInstanceOf<DownloadJobStatus.Canceled>()
    }

    test("pausing stops yt-dlp and keeps what was received, resuming uses it") {
        val engine = FakeEngine(onDownload = { hang(it) })
        val bench = Bench(engine)
        val id = bench.add()
        bench.manager.resume(id)
        bench.status(id) shouldBe DownloadJobStatus.Downloading
        bench.item(id).contentLength shouldBe 100
        bench.manager.pause(id)
        engine.stopped shouldHaveSize 1
        bench.item(id).status shouldBe DownloadStatus.Paused
        bench.job(id).getDownloadedSize() shouldBe 3
        bench.work(id).list()!!.toList() shouldBe listOf("media.f137.mp4.part")

        engine.onDownload = { succeed(it) }
        bench.manager.resume(id)
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Completed }
        engine.calls.map { it.workFolder }.distinct() shouldHaveSize 1
    }

    test("what was received is known after a restart of the application") {
        val engine = FakeEngine(onDownload = { hang(it, bytes = 42) })
        val bench = Bench(engine)
        val id = bench.add()
        bench.manager.resume(id)
        bench.manager.pause(id)
        bench.work(id).resolve("media.webp").writeText("cover")
        bench.work(id).resolve("info.json").writeText("{}")

        val job = YouTubeDownloader(engine, SpeedLimits(MutableStateFlow(0))).createJob(bench.item(id), bench.manager)
        job.boot()
        job.getDownloadedSize() shouldBe 42
    }

    test("a refusal from YouTube is not tried again") {
        val refusal = YouTubeException(YouTubeFailure.PRIVATE, "Private video")
        val engine = FakeEngine(onDownload = { throw refusal })
        val bench = Bench(engine, maxRetries = 5)
        val id = bench.add()
        bench.manager.resume(id)
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Error }
        bench.status(id) shouldBe DownloadJobStatus.Canceled(refusal)
        engine.calls shouldHaveSize 1
    }

    test("a network error is tried again with new addresses, as often as the settings allow") {
        val engine = FakeEngine(onDownload = { throw YouTubeException(YouTubeFailure.NETWORK, "timed out") })
        val bench = Bench(engine, maxRetries = 2)
        val id = bench.add()
        bench.manager.resume(id)
        eventually(5.seconds) {
            bench.status(id).shouldBeInstanceOf<DownloadJobStatus.Canceled>().e.shouldBeInstanceOf<TooManyErrorException>()
        }
        engine.calls shouldHaveSize 3
        engine.forgotten shouldHaveSize 2
    }

    test("a download that moves forward is never given up") {
        var attempts = 0
        val engine = FakeEngine(onDownload = {
            attempts++
            if (attempts == 6) {
                succeed(it)
            } else {
                emit(YouTubeDownloadEvent.Transferring(attempts * 10L, 100))
                throw YouTubeException(YouTubeFailure.NETWORK, "connection lost")
            }
        })
        val bench = Bench(engine, maxRetries = 1)
        val id = bench.add()
        bench.manager.resume(id)
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Completed }
    }

    test("the lowest speed limit wins and a change is applied at once") {
        val engine = FakeEngine(onDownload = { hang(it) })
        val bench = Bench(engine)
        bench.globalLimit.value = 1000
        val id = bench.add(speedLimit = 300)
        bench.manager.resume(id)
        engine.calls.single().speedLimit shouldBe 300
        bench.manager.updateDownloadItem(id, null) { it.speedLimit = 0 }
        eventually(5.seconds) { engine.calls.last().speedLimit shouldBe 1000 }
        bench.globalLimit.value = 0
        eventually(5.seconds) { engine.calls.last().speedLimit shouldBe 0 }
        engine.stopped shouldHaveSize 2
        bench.status(id) shouldBe DownloadJobStatus.Downloading
        bench.manager.pause(id)
    }

    test("the global limit is shared between the videos") {
        val engine = FakeEngine(onDownload = { hang(it) })
        val bench = Bench(engine)
        bench.globalLimit.value = 1000
        val first = bench.add("a.mp4")
        val second = bench.add("b.mp4")
        bench.manager.resume(first)
        bench.manager.resume(second)
        eventually(5.seconds) { engine.calls.takeLast(2).map { it.speedLimit } shouldBe listOf(500, 500) }
        bench.manager.pause(first)
        eventually(5.seconds) { engine.calls.last().speedLimit shouldBe 1000 }
        bench.manager.pause(second)
    }

    test("in a queue, the next video takes the place of the finished one without disturbing the others") {
        val finish = CompletableDeferred<Unit>()
        val engine = FakeEngine(
            info = {
                delay(700.milliseconds)
                videoInfo("Titre")
            },
            onDownload = { hang(it) },
        )
        val bench = Bench(engine, settleTime = 300.milliseconds)
        bench.globalLimit.value = 1000
        val long = bench.add("long.mp4")
        val short = bench.add("short.mp4")
        val next = bench.add(PLACEHOLDER)
        fun callsOf(id: Long) = engine.calls.filter { it.workFolder == bench.work(id) }.map { it.speedLimit }
        bench.manager.resume(long)
        engine.onDownload = { call ->
            if (call.workFolder == bench.work(short)) {
                emit(YouTubeDownloadEvent.Transferring(1, 5))
                finish.await()
                succeed(call)
            } else {
                hang(call)
            }
        }
        bench.manager.resume(short)
        eventually(5.seconds) { callsOf(long) shouldBe listOf(1000, 500) }
        finish.complete(Unit)
        eventually(5.seconds) { bench.item(short).status shouldBe DownloadStatus.Completed }
        bench.manager.resume(next)
        delay(500.milliseconds)
        callsOf(long) shouldBe listOf(1000, 500)
        callsOf(next) shouldBe listOf(500)
        bench.manager.pause(long)
        bench.manager.pause(next)
    }

    test("a speed change does not restart a conversion") {
        val engine = FakeEngine(onDownload = {
            emit(YouTubeDownloadEvent.Transferring(100, 100))
            emit(YouTubeDownloadEvent.Converting)
            awaitCancellation()
        })
        val bench = Bench(engine)
        val id = bench.add()
        bench.manager.resume(id)
        eventually(5.seconds) { bench.status(id) shouldBe DownloadJobStatus.PreparingFile(null) }
        bench.globalLimit.value = 10
        delay(200.milliseconds)
        engine.calls shouldHaveSize 1
        bench.manager.pause(id)
    }

    test("another format starts from nothing") {
        val engine = FakeEngine(onDownload = { hang(it) })
        val bench = Bench(engine)
        val id = bench.add()
        bench.manager.resume(id)
        val mp3 = YouTubeFormat.Audio(AudioCodec.MP3)
        engine.onDownload = { call ->
            call.workFolder.list()!!.toList() shouldBe emptyList()
            succeed(call)
        }
        bench.manager.updateDownloadItem(id, null) {
            (it as YouTubeDownloadItem).format = mp3
            it.name = "video.mp3"
        }
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Completed }
        bench.item(id).format shouldBe mp3
        bench.output.list()!!.toList() shouldBe listOf("video.mp3")
    }

    test("a file that does not come from this download is left alone") {
        val bench = Bench(FakeEngine(onDownload = { hang(it) }))
        val id = bench.add()
        val foreign = bench.output.resolve("video.mp4").apply { writeText("precious") }
        bench.manager.updateDownloadItem(id, null) { it.name = "other.mp4" }
        foreign.readText() shouldBe "precious"
        bench.manager.updateDownloadItem(id, null) { it.name = "video.mp4" }
        bench.manager.resume(id)
        bench.manager.deleteDownload(id, { true })
        foreign.readText() shouldBe "precious"
        bench.work(id).exists() shouldBe false
    }

    test("renaming and deleting a finished download acts on its file") {
        val bench = Bench(FakeEngine())
        val id = bench.add()
        bench.manager.resume(id)
        eventually(5.seconds) {
            bench.item(id).status shouldBe DownloadStatus.Completed
            bench.status(id) shouldBe null
        }
        bench.manager.updateDownloadItem(id, null) { it.name = "renamed.mp4" }
        bench.output.list()!!.toList() shouldBe listOf("renamed.mp4")
        bench.manager.deleteDownload(id, { true })
        bench.output.list()!!.toList() shouldBe emptyList()
    }

    test("restarting forgets everything") {
        val engine = FakeEngine(onDownload = { hang(it) })
        val bench = Bench(engine)
        val id = bench.add()
        bench.manager.resume(id)
        bench.manager.reset(id)
        bench.work(id).exists() shouldBe false
        bench.item(id).status shouldBe DownloadStatus.Added
        bench.item(id).contentLength shouldBe -1
        bench.job(id).getDownloadedSize() shouldBe 0
        engine.forgotten shouldHaveSize 1
    }

    test("removing a download while its file is being copied leaves nothing behind") {
        val bench = Bench(FakeEngine(), delivery = slowDelivery())
        val id = bench.add()
        bench.manager.resume(id)
        eventually(5.seconds) { bench.output.list()!!.toList() shouldBe listOf("video.mp4.datload") }
        bench.status(id) shouldBe DownloadJobStatus.PreparingFile(null)
        bench.manager.deleteDownload(id, { true })
        bench.output.list()!!.toList() shouldBe emptyList()
        bench.work(id).exists() shouldBe false
        bench.list.getAll() shouldBe emptyList()
    }

    test("pausing while the file is being copied keeps what was downloaded") {
        var isSlow = true
        val bench = Bench(FakeEngine(), delivery = slowDelivery { isSlow })
        val id = bench.add()
        bench.manager.resume(id)
        eventually(5.seconds) { bench.output.list()!!.size shouldBe 1 }
        bench.manager.pause(id)
        bench.item(id).status shouldBe DownloadStatus.Paused
        bench.output.list()!!.toList() shouldBe emptyList()
        bench.work(id).resolve("media.mp4").readText() shouldBe "media"
        isSlow = false
        bench.manager.resume(id)
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Completed }
        bench.output.resolve("video.mp4").readText() shouldBe "media"
    }

    test("an output folder that can't be written keeps the downloaded file") {
        val bench = Bench(FakeEngine())
        val id = bench.add()
        bench.output.delete()
        bench.output.writeText("a file where the folder should be")
        bench.manager.resume(id)
        eventually(5.seconds) { bench.item(id).status shouldBe DownloadStatus.Error }
        bench.work(id).resolve("media.mp4").readText() shouldBe "media"
    }
})
