package com.svdatcore.core.downloader.downloaditem.hls

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.downloader.DownloadManagerEvents
import com.svdatcore.core.downloader.DownloadSettings
import com.svdatcore.core.downloader.DownloaderRegistry
import com.svdatcore.core.downloader.NewDownloadItemProps
import com.svdatcore.core.downloader.db.IDownloadListDb
import com.svdatcore.core.downloader.db.IDownloadPartListDb
import com.svdatcore.core.downloader.db.MemoryDownloadListDB
import com.svdatcore.core.downloader.db.MemoryDownloadPartStatesDB
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.EmptyContext
import com.svdatcore.core.downloader.part.MediaSegments
import com.svdatcore.core.downloader.utils.EmptyFileCreator
import com.svdatcore.core.downloader.utils.IDiskStat
import com.svdatcore.core.downloader.utils.OnDuplicateStrategy
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okio.Buffer
import java.io.File
import java.util.Collections
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private class FileServer(private val files: Map<String, String>) : Dispatcher() {
    override fun dispatch(request: RecordedRequest): MockResponse {
        val content = files[request.url.encodedPath] ?: return MockResponse.Builder().code(404).build()
        val range = request.headers["range"] ?: return MockResponse.Builder().body(content.toBody()).build()
        val (from, to) = range.removePrefix("bytes=").split("-").map { it.toInt() }
        return MockResponse.Builder().code(206)
            .setHeader("Content-Range", "bytes $from-$to/${content.length}")
            .body(content.substring(from, to + 1).toBody())
            .build()
    }

    private fun String.toBody() = Buffer().writeString(this, Charsets.ISO_8859_1)
}

/** Sends the segments little by little, so that the download is not completed during the test. */
private class SlowSegments(files: Map<String, String>) : Dispatcher() {
    private val server = FileServer(files)

    override fun dispatch(request: RecordedRequest): MockResponse {
        val response = server.dispatch(request)
        if (!request.url.encodedPath.endsWith(".ts")) return response
        return response.newBuilder().throttleBody(10, 200, TimeUnit.MILLISECONDS).build()
    }
}

/** Keeps the segments until everyone waits at the [barrier], so that they all end at the same time. */
private class SimultaneousSegments(
    files: Map<String, String>,
    private val barrier: CyclicBarrier,
) : Dispatcher() {
    private val server = FileServer(files)

    override fun dispatch(request: RecordedRequest): MockResponse {
        if (request.url.encodedPath.endsWith(".ts")) {
            barrier.await(10, TimeUnit.SECONDS)
        }
        return server.dispatch(request)
    }
}

/** The answers for the [held] segments do not end until [isOpen]. */
private class HeldSegments(files: Map<String, String>, private val held: Set<String>) : Dispatcher() {
    private val server = FileServer(files)
    val askedSegments: MutableList<String> = Collections.synchronizedList(mutableListOf())

    @Volatile
    var isOpen = false

    override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.url.encodedPath
        val response = server.dispatch(request)
        if (!path.endsWith(".ts")) return response
        askedSegments += path
        if (isOpen || path !in held) return response
        return response.newBuilder().onResponseBody(SocketEffect.Stall).build()
    }
}

/** Once [isExpired], the links of the [expiring] files are refused: those of many sites only work for a few hours. */
private class ExpiringLinks(
    files: Map<String, String>,
    private val expiring: Set<String>,
    held: Set<String>,
) : Dispatcher() {
    private val server = HeldSegments(files, held)
    val askedSegments get() = server.askedSegments

    @Volatile
    var isExpired = false

    override fun dispatch(request: RecordedRequest): MockResponse {
        val response = server.dispatch(request)
        if (isExpired && request.url.encodedPath in expiring) return MockResponse.Builder().code(403).build()
        return response
    }
}

/** Each reading of the playlist gives new links to the same segments. */
private class RenewedLinks(
    private val contents: List<String>,
    /** null when the server refuses the link of the video */
    private val playlistOf: (reading: Int, links: List<String>) -> String?,
    /** null when the server sends the segment */
    private val errorCodeOf: (reading: Int, segment: Int) -> Int?,
) : Dispatcher() {
    val readings = AtomicInteger()

    /** the reading which gave the link, and the index of the segment */
    val sentSegments: MutableList<Pair<Int, Int>> = Collections.synchronizedList(mutableListOf())

    override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.url.encodedPath
        if (path.endsWith(".m3u8")) {
            val reading = readings.incrementAndGet()
            val playlist = playlistOf(reading, contents.indices.map { "/$reading/$it.ts" })
            return if (playlist == null) MockResponse(code = 403) else MockResponse(body = playlist)
        }
        val (reading, segment) = path.removeSuffix(".ts").split("/").takeLast(2).map { it.toInt() }
        errorCodeOf(reading, segment)?.let { return MockResponse(code = it) }
        sentSegments += reading to segment
        return MockResponse(body = contents[segment])
    }
}

class HLSDownloadJobTest : FunSpec({
    val folder = tempdir()

    fun downloadOf(link: String, name: String) = NewDownloadItemProps(
        downloadItem = HLSDownloadItem(id = -1, folder = folder.path, name = name, dateAdded = 0, link = link),
        extraConfig = null,
        onDuplicateStrategy = OnDuplicateStrategy.Abort,
        context = EmptyContext,
    )

    fun managerOf(name: String, dlListDb: IDownloadListDb, partListDb: IDownloadPartListDb) = DownloadManager(
        dlListDb = dlListDb,
        partListDb = partListDb,
        settings = DownloadSettings(),
        emptyFileCreator = EmptyFileCreator(
            object : IDiskStat {
                override fun getRemainingSpace(path: File): Long = Long.MAX_VALUE
            },
            useSparseFile = { false },
        ),
        downloaderRegistry = DownloaderRegistry().apply { add(HLSDownloader(lazy { testClient })) },
        downloadDataFolder = folder.resolve("parts-$name"),
    )

    suspend fun startDownload(
        name: String,
        dispatcher: Dispatcher,
        dlListDb: IDownloadListDb = MemoryDownloadListDB(),
        partListDb: IDownloadPartListDb = MemoryDownloadPartStatesDB(),
        block: suspend (manager: DownloadManager, id: Long) -> Unit,
    ) {
        val server = MockWebServer().also {
            it.dispatcher = dispatcher
            it.start()
        }
        val manager = managerOf(name, dlListDb, partListDb)
        try {
            manager.boot()
            val id = manager.addDownload(downloadOf(server.url("/film/index.m3u8").toString(), name))
            manager.resume(id)
            block(manager, id)
        } finally {
            manager.scope.cancel()
            server.close()
        }
    }

    suspend fun download(name: String, files: Map<String, String>): File {
        startDownload(name, FileServer(files)) { manager, _ ->
            eventually(10.seconds) {
                manager.getDownloadList().single().status shouldBe DownloadStatus.Completed
            }
        }
        return folder.resolve(name)
    }

    fun segmentFilesOf(name: String) = folder.resolve("parts-$name").walk().filter { it.isFile }.toList()

    fun playlist(vararg lines: String) =
        (listOf("#EXTM3U", "#EXT-X-VERSION:7", "#EXT-X-TARGETDURATION:4") + lines + "#EXT-X-ENDLIST").joinToString("\n")

    test("the file of an fMP4 stream starts with its initialization segment") {
        val segments = (0..11).associate { "/film/part$it.m4s" to "<part $it>" }
        val lines = segments.keys.flatMap { listOf("#EXTINF:4,", it) }

        val file = download(
            "film.mp4",
            segments + mapOf(
                "/film/index.m3u8" to playlist("#EXT-X-MAP:URI=\"init.mp4\"", *lines.toTypedArray()),
                "/film/init.mp4" to "<init>",
            )
        )

        file.readText() shouldBe "<init>" + segments.values.joinToString("")
    }

    test("the file of an fMP4 stream says how long it lasts") {
        val file = download(
            "length.mp4",
            mapOf(
                "/film/index.m3u8" to
                        playlist("#EXT-X-MAP:URI=\"init.mp4\"", "#EXTINF:4,", "a.m4s", "#EXTINF:2.5,", "b.m4s"),
                "/film/init.mp4" to mp4(movieHeader(0), after = "").toString(Charsets.ISO_8859_1),
                "/film/a.m4s" to "<a>",
                "/film/b.m4s" to "<b>",
            )
        )

        file.readBytes() shouldBe mp4(movieHeader(6_500), after = "<a><b>")
    }

    test("a stream made of the pieces of a single file gives this file") {
        val file = download(
            "single.mp4",
            mapOf(
                "/film/all.mp4" to "<init><a><bb>",
                "/film/index.m3u8" to playlist(
                    "#EXT-X-MAP:URI=\"all.mp4\",BYTERANGE=\"6@0\"",
                    "#EXTINF:4,", "#EXT-X-BYTERANGE:3@6", "all.mp4",
                    "#EXTINF:4,", "#EXT-X-BYTERANGE:4", "all.mp4",
                ),
            )
        )

        file.readText() shouldBe "<init><a><bb>"
    }

    test(".ts streams are still joined") {
        val file = download(
            "film.ts",
            mapOf(
                "/film/index.m3u8" to playlist("#EXTINF:4,", "a.ts", "#EXTINF:4,", "b.ts"),
                "/film/a.ts" to "<a>",
                "/film/b.ts" to "<b>",
            )
        )

        file.readText() shouldBe "<a><b>"
    }

    test("the segments are deleted once the download is completed") {
        val segments = (0..11).associate { "/film/part$it.ts" to "<part $it>" }

        val file = download(
            "clean.ts",
            segments + ("/film/index.m3u8" to
                    playlist(*segments.keys.flatMap { listOf("#EXTINF:4,", it) }.toTypedArray())),
        )

        file.readText() shouldBe segments.values.joinToString("")
        segmentFilesOf("clean.ts") shouldBe emptyList()
    }

    test("the segments are deleted when the download is removed before its end") {
        val segments = (0..11).associate { "/film/part$it.ts" to "<part $it>".repeat(100) }
        val playlist = playlist(*segments.keys.flatMap { listOf("#EXTINF:4,", it) }.toTypedArray())

        startDownload("removed.ts", SlowSegments(segments + ("/film/index.m3u8" to playlist))) { manager, id ->
            eventually(10.seconds) {
                segmentFilesOf("removed.ts").any { it.length() > 0 } shouldBe true
            }

            manager.deleteDownload(id, { true })

            segmentFilesOf("removed.ts") shouldBe emptyList()
        }
    }

    test("after a pause, only the missing segments are asked, and only once") {
        val segments = (0..19).associate { "/film/part$it.ts" to "<part $it>".repeat(100) }
        val held = setOf("/film/part18.ts", "/film/part19.ts")
        val playlist = playlist(*segments.keys.flatMap { listOf("#EXTINF:4,", it) }.toTypedArray())
        val server = HeldSegments(segments + ("/film/index.m3u8" to playlist), held)

        startDownload("resumed.ts", server) { manager, id ->
            val job = manager.downloadJobs.single() as HLSDownloadJob
            eventually(10.seconds) { job.getParts().count { it.isCompleted } shouldBe segments.size - held.size }
            manager.pause(id)
            // a cleaning program for example
            val deleted = segmentFilesOf("resumed.ts").filter { it.name.toInt() < 12 }
            deleted.forEach { it.delete() shouldBe true }

            server.askedSegments.clear()
            server.isOpen = true
            manager.resume(id)
            eventually(10.seconds) { manager.getDownloadList().single().status shouldBe DownloadStatus.Completed }

            server.askedSegments shouldContainExactlyInAnyOrder (0..11).map { "/film/part$it.ts" } + held
        }
        folder.resolve("resumed.ts").readText() shouldBe segments.values.joinToString("")
    }

    /** The first link of a video, then a new one for the same video. The last segments are never sent by the first one. */
    class ExpiringVideo {
        val contents = (0..11).map { "<part $it>".repeat(100) }
        val missing = listOf(10, 11)

        private val files = listOf("film", "new").flatMap { folder ->
            val links = contents.indices.map { "/$folder/part$it.ts" }
            links.zip(contents) + ("/$folder/index.m3u8" to
                    playlist(*links.flatMap { listOf("#EXTINF:4,", it) }.toTypedArray()))
        }.toMap()
        val server = ExpiringLinks(
            files = files,
            expiring = files.keys.filter { it.startsWith("/film/") }.toSet(),
            held = missing.map { "/film/part$it.ts" }.toSet(),
        )
        val newLinksOfMissing = missing.map { "/new/part$it.ts" }
    }

    suspend fun HLSDownloadJob.waitForAllBut(missing: List<Int>) = eventually(10.seconds) {
        getParts().filterNot { it.isCompleted }.map { it.segmentIndex.toInt() } shouldBe missing
    }

    suspend fun DownloadManager.waitForCompletion() = eventually(10.seconds) {
        getDownloadList().single().status shouldBe DownloadStatus.Completed
    }

    suspend fun DownloadManager.newLink() = getDownloadList().single().link.replace("/film/", "/new/")

    /** What the window that changes a link reads before the change is saved. */
    suspend fun manifestOf(link: String) = HLSDownloadJobExtraConfig(
        testClient.connect(HLSDownloadCredentials(link = link), null, null)
            .use { HLSResponseInfo.fromConnection(it) }
            .hlsManifest
    )

    test("when the links have expired, only the missing segments are asked with the new ones") {
        val video = ExpiringVideo()
        val savedParts = MemoryDownloadPartStatesDB()

        startDownload("expired.ts", video.server, partListDb = savedParts) { manager, id ->
            val job = manager.downloadJobs.single() as HLSDownloadJob
            job.waitForAllBut(video.missing)
            manager.pause(id)
            video.server.isExpired = true
            video.server.askedSegments.clear()
            val downloadedSize = job.getDownloadedSize()
            val newLink = manager.newLink()

            manager.updateDownloadItem(id, manifestOf(newLink)) { it.link = newLink }

            job.getDownloadedSize() shouldBe downloadedSize
            (savedParts.getParts(id) as MediaSegments).list.map { it.link to it.isCompleted } shouldBe
                    video.contents.indices.map { "/new/part$it.ts" to (it !in video.missing) }

            manager.resume(id)
            manager.waitForCompletion()
            video.server.askedSegments shouldContainExactlyInAnyOrder video.newLinksOfMissing
        }
        folder.resolve("expired.ts").readText() shouldBe video.contents.joinToString("")
    }

    test("a new link given without its list of segments: the list is asked again") {
        val video = ExpiringVideo()

        startDownload("unread.ts", video.server) { manager, id ->
            (manager.downloadJobs.single() as HLSDownloadJob).waitForAllBut(video.missing)
            manager.pause(id)
            video.server.isExpired = true
            video.server.askedSegments.clear()
            val newLink = manager.newLink()

            // the user did not wait for the answer of the server
            manager.updateDownloadItem(id, null) { it.link = newLink }

            manager.resume(id)
            manager.waitForCompletion()
            video.server.askedSegments shouldContainExactlyInAnyOrder video.newLinksOfMissing
        }
        folder.resolve("unread.ts").readText() shouldBe video.contents.joinToString("")
    }

    test("a new link without its list of segments is not forgotten when the application is closed") {
        val video = ExpiringVideo()
        val savedItems = MemoryDownloadListDB()
        val savedParts = MemoryDownloadPartStatesDB()

        startDownload("closed.ts", video.server, savedItems, savedParts) { manager, id ->
            (manager.downloadJobs.single() as HLSDownloadJob).waitForAllBut(video.missing)
            manager.pause(id)
            video.server.isExpired = true
            video.server.askedSegments.clear()
            val newLink = manager.newLink()
            manager.updateDownloadItem(id, null) { it.link = newLink }
            manager.downloadJobs.single().close()

            val nextManager = managerOf("closed.ts", savedItems, savedParts)
            try {
                nextManager.boot()
                nextManager.resume(id)
                nextManager.waitForCompletion()
            } finally {
                nextManager.scope.cancel()
            }
            video.server.askedSegments shouldContainExactlyInAnyOrder video.newLinksOfMissing
        }
        folder.resolve("closed.ts").readText() shouldBe video.contents.joinToString("")
    }

    test("a new link given during the download is used at once") {
        val video = ExpiringVideo()

        startDownload("active.ts", video.server) { manager, id ->
            (manager.downloadJobs.single() as HLSDownloadJob).waitForAllBut(video.missing)
            video.server.isExpired = true
            video.server.askedSegments.clear()
            val newLink = manager.newLink()

            manager.updateDownloadItem(id, manifestOf(newLink)) { it.link = newLink }

            manager.waitForCompletion()
            video.server.askedSegments shouldContainExactlyInAnyOrder video.newLinksOfMissing
        }
        folder.resolve("active.ts").readText() shouldBe video.contents.joinToString("")
    }

    test("the initialization segment of an fMP4 stream is kept when the links change") {
        val segments = (0..5).map { "<part $it>".repeat(100) }
        fun files(folder: String) = mapOf("/$folder/init.mp4" to "<init $folder>") +
                segments.mapIndexed { index, content -> "/$folder/part$index.ts" to content } +
                ("/$folder/index.m3u8" to playlist(
                    "#EXT-X-MAP:URI=\"/$folder/init.mp4\"",
                    *segments.indices.flatMap { listOf("#EXTINF:4,", "/$folder/part$it.ts") }.toTypedArray(),
                ))
        val server = ExpiringLinks(
            files = files("film") + files("new"),
            expiring = files("film").keys,
            held = setOf("/film/part5.ts"),
        )

        startDownload("expired.mp4", server) { manager, id ->
            // the initialization segment is the first part
            (manager.downloadJobs.single() as HLSDownloadJob).waitForAllBut(listOf(6))
            manager.pause(id)
            server.isExpired = true
            server.askedSegments.clear()
            val newLink = manager.newLink()

            manager.updateDownloadItem(id, manifestOf(newLink)) { it.link = newLink }

            manager.resume(id)
            manager.waitForCompletion()
            server.askedSegments shouldContainExactlyInAnyOrder listOf("/new/part5.ts")
        }
        folder.resolve("expired.mp4").readText() shouldBe "<init film>" + segments.joinToString("")
    }

    test("a new link to another video starts again from the beginning") {
        val video = ExpiringVideo()
        val other = (0..2).associate { "/other/part$it.ts" to "<other $it>" }
        val lines = other.keys.flatMap { listOf("#EXTINF:3,", it) }.toTypedArray()
        val others = FileServer(other + ("/other/index.m3u8" to playlist(*lines)))
        val server = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val isOther = request.url.encodedPath.startsWith("/other/")
                return if (isOther) others.dispatch(request) else video.server.dispatch(request)
            }
        }

        startDownload("another.ts", server) { manager, id ->
            (manager.downloadJobs.single() as HLSDownloadJob).waitForAllBut(video.missing)
            manager.pause(id)
            val otherLink = manager.getDownloadList().single().link.replace("/film/", "/other/")

            manager.updateDownloadItem(id, manifestOf(otherLink)) { it.link = otherLink }

            manager.resume(id)
            manager.waitForCompletion()
        }
        folder.resolve("another.ts").readText() shouldBe other.values.joinToString("")
    }

    val renewedContents = (0..11).map { "<part $it>".repeat(100) }
    fun sameVideo(links: List<String>) = playlist(*links.flatMap { listOf("#EXTINF:4,", it) }.toTypedArray())

    test("when the links of the segments expire during the download, the playlist gives new ones") {
        val server = RenewedLinks(
            contents = renewedContents,
            playlistOf = { _, links -> sameVideo(links) },
            errorCodeOf = { reading, segment -> if (reading == 1 && segment >= 10) 403 else null },
        )

        startDownload("renewed.ts", server) { manager, _ ->
            eventually(40.seconds) { manager.getDownloadList().single().status shouldBe DownloadStatus.Completed }
        }

        server.readings.get() shouldBe 2
        server.sentSegments shouldContainExactlyInAnyOrder (0..9).map { 1 to it } + (10..11).map { 2 to it }
        folder.resolve("renewed.ts").readText() shouldBe renewedContents.joinToString("")
    }

    test("what is downloaded is kept when the playlist now gives another video, and it is only asked once") {
        val server = RenewedLinks(
            contents = renewedContents,
            playlistOf = { reading, links -> sameVideo(if (reading == 1) links else links.drop(1)) },
            errorCodeOf = { _, segment -> if (segment >= 10) 403 else null },
        )

        startDownload("other-video.ts", server) { manager, _ ->
            val job = manager.downloadJobs.single() as HLSDownloadJob
            eventually(60.seconds) { manager.getDownloadList().single().status shouldBe DownloadStatus.Error }

            server.readings.get() shouldBe 2
            job.waitForAllBut(listOf(10, 11))
            job.getParts().map { it.link } shouldBe renewedContents.indices.map { "/1/$it.ts" }
        }
    }

    test("the download stops when the link of the video is refused too") {
        val server = RenewedLinks(
            contents = renewedContents,
            playlistOf = { reading, links -> if (reading == 1) sameVideo(links) else null },
            errorCodeOf = { _, segment -> if (segment >= 10) 403 else null },
        )

        startDownload("refused-video.ts", server) { manager, _ ->
            val job = manager.downloadJobs.single() as HLSDownloadJob
            eventually(60.seconds) { manager.getDownloadList().single().status shouldBe DownloadStatus.Error }

            server.readings.get() shouldBe 2
            job.waitForAllBut(listOf(10, 11))
        }
    }

    test("the playlist is not read again when the server refuses the segments of a new download") {
        val server = RenewedLinks(
            contents = renewedContents,
            playlistOf = { _, links -> sameVideo(links) },
            errorCodeOf = { _, _ -> 403 },
        )

        startDownload("forbidden.ts", server) { manager, _ ->
            eventually(40.seconds) { manager.getDownloadList().single().status shouldBe DownloadStatus.Error }

            server.readings.get() shouldBe 1
        }
    }

    test("the links which expire while the video waits for a busy server are renewed") {
        val film = (0..19).associate { "/film/part$it.ts" to "<part $it>".repeat(1000) }
        val films = SlowSegments(film + ("/film/index.m3u8" to sameVideo(film.keys.toList())))
        val isFull = AtomicBoolean(true)
        val others = RenewedLinks(
            contents = renewedContents,
            playlistOf = { _, links -> sameVideo(links) },
            errorCodeOf = { reading, _ -> if (isFull.get()) 503 else 403.takeIf { reading == 1 } },
        )
        val server = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val isFilm = request.url.encodedPath.startsWith("/film")
                return if (isFilm) films.dispatch(request) else others.dispatch(request)
            }
        }

        startDownload("busy-film.ts", server) { manager, _ ->
            val link = manager.getDownloadList().single().link.replace("film", "other")
            val id = manager.addDownload(downloadOf(link, "waiting.ts"))
            val events = Collections.synchronizedList(mutableListOf<DownloadManagerEvents>())
            manager.scope.launch(start = CoroutineStart.UNDISPATCHED) {
                manager.listOfJobsEvents.filter { it.downloadItem.id == id }.collect(events::add)
            }
            manager.resume(id)
            eventually(20.seconds) { events.count { it is DownloadManagerEvents.OnJobWaiting } shouldBe 1 }

            isFull.set(false)

            eventually(20.seconds) { events.count { it is DownloadManagerEvents.OnJobCompleted } shouldBe 1 }
            events.count { it is DownloadManagerEvents.OnJobCanceled } shouldBe 0
        }
        folder.resolve("waiting.ts").readText() shouldBe renewedContents.joinToString("")
    }

    test("a video which waits for a busy server only starts again when a segment is accepted") {
        val film = (0..19).associate { "/film/part$it.ts" to "<part $it>".repeat(1000) }
        val other = (0..9).associate { "/other/part$it.ts" to "<part $it>" }
        val playlists = mapOf("/film" to film, "/other" to other).map { (path, segments) ->
            "$path/index.m3u8" to playlist(*segments.keys.flatMap { listOf("#EXTINF:4,", it) }.toTypedArray())
        }
        val films = SlowSegments(film + playlists)
        val others = FileServer(other + playlists)
        val isFull = AtomicBoolean(true)
        val server = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                return when {
                    path.startsWith("/film") -> films.dispatch(request)
                    path.endsWith(".ts") && isFull.get() -> MockResponse.Builder().code(503).build()
                    else -> others.dispatch(request)
                }
            }
        }
        startDownload("film.ts", server) { manager, _ ->
            val link = manager.getDownloadList().single().link.replace("film", "other")
            val id = manager.addDownload(downloadOf(link, "other.ts"))
            val events = Collections.synchronizedList(mutableListOf<DownloadManagerEvents>())
            manager.scope.launch(start = CoroutineStart.UNDISPATCHED) {
                manager.listOfJobsEvents.filter { it.downloadItem.id == id }.collect(events::add)
            }
            manager.resume(id)
            eventually(20.seconds) { events.count { it is DownloadManagerEvents.OnJobWaiting } shouldBe 1 }
            events.clear()
            eventually(15.seconds) { events.count { it is DownloadManagerEvents.OnJobWaiting } shouldBe 2 }
            events.count { it is DownloadManagerEvents.OnJobStarted } shouldBe 0

            isFull.set(false)
            eventually(10.seconds) { events.count { it is DownloadManagerEvents.OnJobCompleted } shouldBe 1 }
            events.count { it is DownloadManagerEvents.OnJobStarted } shouldBe 1
        }
        folder.resolve("other.ts").readText() shouldBe other.values.joinToString("")
    }

    test("segments which end at the same time are joined only once") {
        val segments = (1..4).associate { "/film/part$it.ts" to "<part $it>" }
        val playlist = playlist(*segments.keys.flatMap { listOf("#EXTINF:4,", it) }.toTypedArray())

        // the order in which the last segments end is a matter of chance
        repeat(20) { attempt ->
            val barrier = CyclicBarrier(segments.size + 1)
            val files = segments + ("/film/index.m3u8" to playlist)
            startDownload("together$attempt.ts", SimultaneousSegments(files, barrier)) { manager, _ ->
                val completions = AtomicInteger()
                manager.scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    manager.listOfJobsEvents.collect {
                        if (it is DownloadManagerEvents.OnJobCompleted) completions.incrementAndGet()
                    }
                }
                barrier.await(10, TimeUnit.SECONDS)

                eventually(10.seconds) { completions.get() shouldBe 1 }
                delay(50.milliseconds)
                completions.get() shouldBe 1
            }
            folder.resolve("together$attempt.ts").readText() shouldBe segments.values.joinToString("")
        }
    }

    test("a download whose segments could not be joined can be resumed") {
        val files = mapOf("/film/index.m3u8" to playlist("#EXTINF:4,", "a.ts"), "/film/a.ts" to "<a>")
        val barrier = CyclicBarrier(2)

        startDownload("blocked.ts", SimultaneousSegments(files, barrier)) { manager, id ->
            // a folder which has the name of the file
            val obstacle = folder.resolve("blocked.ts").also { it.mkdirs() }
            barrier.await(10, TimeUnit.SECONDS)
            eventually(10.seconds) {
                manager.getDownloadList().single().status shouldBe DownloadStatus.Error
            }
            obstacle.delete()

            manager.resume(id)

            eventually(10.seconds) {
                manager.getDownloadList().single().status shouldBe DownloadStatus.Completed
            }
        }

        folder.resolve("blocked.ts").readText() shouldBe "<a>"
    }

    test("a removal goes to its end even if its caller is cancelled") {
        val files = mapOf("/film/index.m3u8" to playlist("#EXTINF:4,", "a.ts"), "/film/a.ts" to "<a>")

        startDownload("cancelled.ts", FileServer(files)) { manager, id ->
            eventually(10.seconds) {
                manager.getDownloadList().single().status shouldBe DownloadStatus.Completed
            }

            coroutineScope {
                launch {
                    manager.deleteDownload(id, { cancel(); true })
                }
            }

            folder.resolve("cancelled.ts").exists() shouldBe false
            manager.getDownloadList() shouldBe emptyList()
        }
    }
})
