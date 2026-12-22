package com.svdatcore.core.downloader.downloaditem.http

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.downloader.DownloadManagerEvents
import com.svdatcore.core.downloader.DownloadSettings
import com.svdatcore.core.downloader.DownloaderRegistry
import com.svdatcore.core.downloader.NewDownloadItemProps
import com.svdatcore.core.downloader.db.IDownloadListDb
import com.svdatcore.core.downloader.db.IDownloadPartListDb
import com.svdatcore.core.downloader.db.MemoryDownloadListDB
import com.svdatcore.core.downloader.db.MemoryDownloadPartStatesDB
import com.svdatcore.core.downloader.downloaditem.DownloadItemContext
import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.EmptyContext
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.core.downloader.downloaditem.RetryDelays
import com.svdatcore.core.downloader.downloaditem.contexts.Queue
import com.svdatcore.core.downloader.downloaditem.contexts.ResumedBy
import com.svdatcore.core.downloader.downloaditem.contexts.ResumingInfo
import com.svdatcore.core.downloader.downloaditem.contexts.User
import com.svdatcore.core.downloader.downloaditem.hls.testClient
import com.svdatcore.core.downloader.utils.EmptyFileCreator
import com.svdatcore.core.downloader.utils.IDiskStat
import com.svdatcore.core.downloader.utils.OnDuplicateStrategy
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okio.Buffer
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.BitSet
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

private const val MB = 1024 * 1024
private const val CONNECTIONS = 4

class HttpDownloadJobTest : FunSpec({
    val folder = tempdir()
    val content = Random(1).nextBytes(8 * MB + 321)
    // each finished file, with its size at that moment
    val finishedOutputs = ConcurrentHashMap<String, Long>()

    fun createManager(
        name: String,
        settings: DownloadSettings,
        dlListDb: IDownloadListDb = MemoryDownloadListDB(),
        partListDb: IDownloadPartListDb = MemoryDownloadPartStatesDB(),
    ) = DownloadManager(
        dlListDb = dlListDb,
        partListDb = partListDb,
        settings = settings,
        emptyFileCreator = EmptyFileCreator(
            object : IDiskStat {
                override fun getRemainingSpace(path: File): Long = Long.MAX_VALUE
            },
            useSparseFile = { true },
        ),
        downloaderRegistry = DownloaderRegistry().apply { add(HttpDownloader(lazy { testClient })) },
        downloadDataFolder = folder.resolve("parts-$name"),
        finishFile = { finishedOutputs[it.name] = it.length() },
    )

    fun downloadOf(link: String, name: String, knownLength: Long = IDownloadItem.LENGTH_UNKNOWN) =
        NewDownloadItemProps(
            downloadItem = HttpDownloadItem(
                link = link, id = -1, folder = folder.path, name = name, contentLength = knownLength,
            ),
            extraConfig = null,
            onDuplicateStrategy = OnDuplicateStrategy.Abort,
            context = EmptyContext,
        )

    suspend fun withDownload(
        name: String,
        dispatcher: Dispatcher,
        settings: DownloadSettings = DownloadSettings(defaultThreadCount = CONNECTIONS),
        knownLength: Long = IDownloadItem.LENGTH_UNKNOWN,
        startedBy: DownloadItemContext = EmptyContext,
        /** until then nobody answers, as when the network is down */
        reachableAfter: Duration = Duration.ZERO,
        block: suspend (manager: DownloadManager, id: Long) -> Unit,
    ) {
        val server = MockWebServer().also { it.dispatcher = dispatcher }
        val address = InetAddress.getByName("127.0.0.1")
        val port = ServerSocket(0, 1, address).use { it.localPort }
        if (reachableAfter == Duration.ZERO) server.start(address, port)
        val manager = createManager(name, settings)
        try {
            manager.boot()
            val id = manager.addDownload(downloadOf("http://127.0.0.1:$port/$name", name, knownLength))
            manager.resume(id, startedBy)
            if (reachableAfter != Duration.ZERO) manager.scope.launch {
                delay(reachableAfter)
                server.start(address, port)
            }
            block(manager, id)
        } finally {
            manager.scope.cancel()
            server.close()
        }
    }

    suspend fun DownloadManager.status() = getDownloadList().single().status

    suspend fun DownloadManager.awaitCompletion(name: String, limit: Duration = 20.seconds) {
        eventually(limit) { status() shouldBe DownloadStatus.Completed }
        folder.resolve(name).readBytes().contentEquals(content) shouldBe true
    }

    suspend fun download(name: String, dispatcher: Dispatcher): Duration = measureTime {
        withDownload(name, dispatcher) { manager, _ -> manager.awaitCompletion(name) }
    }

    /** the events of the downloads from now on */
    fun DownloadManager.recordEvents(): List<DownloadManagerEvents> {
        val events = Collections.synchronizedList(mutableListOf<DownloadManagerEvents>())
        scope.launch(start = CoroutineStart.UNDISPATCHED) { listOfJobsEvents.collect { events += it } }
        return events
    }

    /** It ends by itself: coroutines that always have something to do may leave another one waiting forever. */
    suspend fun keepProcessorBusy(time: Duration) {
        val load = CoroutineScope(Dispatchers.Default)
        val end = System.nanoTime() + time.inWholeNanoseconds
        repeat(Runtime.getRuntime().availableProcessors()) {
            load.launch {
                while (System.nanoTime() < end) {
                    val pause = System.nanoTime() + 100_000
                    while (System.nanoTime() < pause) Thread.onSpinWait()
                    yield()
                }
            }
        }
        delay(20.milliseconds)
    }

    fun changingServer(before: Dispatcher, after: Dispatcher, hasChanged: AtomicBoolean) = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse =
            (if (hasChanged.get()) after else before).dispatch(request)
    }

    /** about [bytesPerSecond] for one connection */
    fun MockResponse.Builder.limitedTo(bytesPerSecond: Int) =
        throttleBody(bytesPerSecond / 20L, 50, TimeUnit.MILLISECONDS)

    test("a file is downloaded with several connections") {
        val server = RangeServer(content)
        download("several", server)

        server.ranges.size shouldBeGreaterThanOrEqual CONNECTIONS
        server.ranges.distinctBy { it.first }.size shouldBe server.ranges.size
        finishedOutputs["several"] shouldBe content.size.toLong()
    }

    test("a slow connection leaves its work to the fast ones") {
        // alone, the first part would need 20 seconds
        val server = RangeServer(content) { index, _, response ->
            response.limitedTo(if (index == 0) 100 * 1024 else 4 * MB)
        }
        download("slow", server) shouldBeLessThan 8.seconds
    }

    test("a connection which does not answer anymore is replaced") {
        val server = RangeServer(content) { index, _, response ->
            if (index == 1) response.onResponseBody(SocketEffect.Stall) else response.limitedTo(MB)
        }
        // without this, the connection would be given up after 10 seconds only
        download("silent", server) shouldBeLessThan 8.seconds
    }

    test("no connection is replaced when all of them are silent: the network is cut") {
        val server = RangeServer(content) { _, _, response -> response.onResponseBody(SocketEffect.Stall) }
        withDownload("cut", server) { manager, _ ->
            eventually(5.seconds) { server.ranges.size shouldBe CONNECTIONS }
            delay(5.seconds)
            server.ranges.size shouldBe CONNECTIONS
            manager.status() shouldBe DownloadStatus.Downloading
        }
    }

    test("a request which is never answered is sent again") {
        val server = RangeServer(content) { index, _, response ->
            if (index == 1) response.onResponseStart(SocketEffect.Stall) else response.limitedTo(MB)
        }
        download("unanswered", server) shouldBeLessThan 8.seconds
    }

    test("a server which answers slowly is not asked twice") {
        val server = RangeServer(content, answerDelay = 4.seconds) { _, _, response -> response }
        // one answer for the test of the link, then one for all the parts together
        download("slow answers", server) shouldBeLessThan 10.seconds
        server.ranges.distinctBy { it.first }.size shouldBe server.ranges.size
    }

    test("a server which shortens the parts is asked for the rest at once") {
        val pieces = 40
        val size = content.size / pieces
        val server = RangeServer(content) { _, range, response ->
            val last = range.last.coerceAtMost(range.first + size)
            response
                .body(Buffer().write(content, range.first.toInt(), (last - range.first + 1).toInt()))
                .setHeader("Content-Range", "bytes ${range.first}-$last/${content.size}")
        }
        download("shortened", server) shouldBeLessThan 2.seconds
    }

    test("a server which refuses some connections still gives the file") {
        val server = RangeServer(content) { index, _, response ->
            if (index % 3 == 2) MockResponse.Builder().code(503) else response.limitedTo(4 * MB)
        }
        download("busy", server) shouldBeLessThan 15.seconds
    }

    test("a failure of the first request does not leave the download with a single connection") {
        val server = RangeServer(content)
        val isFirst = AtomicBoolean(true)
        download("first", object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (isFirst.getAndSet(false)) MockResponse.Builder().code(503).build() else server.dispatch(request)
        })
        server.ranges.size shouldBeGreaterThanOrEqual CONNECTIONS
    }

    val withRetries = DownloadSettings(defaultThreadCount = CONNECTIONS, maxDownloadRetryCount = 3)
    // the second try comes after 3 seconds
    val firstTryIsOver = 5.seconds

    test("a file of a queue waits for the network instead of failing at once") {
        withDownload(
            "queued", RangeServer(content), withRetries,
            startedBy = ResumedBy(Queue(1)), reachableAfter = firstTryIsOver,
        ) { manager, _ -> manager.awaitCompletion("queued") }
    }

    test("a link which was checked before waits for the network too") {
        withDownload(
            "checked", RangeServer(content), withRetries,
            knownLength = content.size.toLong(), reachableAfter = firstTryIsOver,
        ) { manager, _ -> manager.awaitCompletion("checked") }
    }

    test("a link which never worked shows its error at once") {
        withDownload(
            "wrong", RangeServer(content), withRetries,
            startedBy = ResumedBy(User), reachableAfter = firstTryIsOver,
        ) { manager, _ ->
            eventually(firstTryIsOver) { manager.status() shouldBe DownloadStatus.Error }
            delay(firstTryIsOver)
            manager.status() shouldBe DownloadStatus.Error
        }
    }

    test("connections which fail together are one failure, and the wait which follows can be stopped") {
        val server = RangeServer(content) { index, _, response ->
            if (index < CONNECTIONS) response.onResponseBody(SocketEffect.CloseSocket())
            else MockResponse.Builder().code(503)
        }
        withDownload("failure", server, withRetries) { manager, _ ->
            val job = manager.downloadJobs.single()
            val retrying = withTimeout(20.seconds) { job.status.filterIsInstance<DownloadJobStatus.Retrying>().first() }
            retrying.timeUntilRetry shouldBe RetryDelays.after(0).inWholeMilliseconds

            manager.stopAll()
            manager.status() shouldBe DownloadStatus.Paused
            job.isDownloadActive.value shouldBe false
        }
    }

    test("a file waits while another one uses all the connections of the server") {
        // it lasts longer than the only try which is allowed
        val first = RangeServer(content) { _, _, response -> response.limitedTo(MB / 4) }
        val second = RangeServer(content)
        val isFull = AtomicBoolean(true)
        val server = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.url.encodedPath == "/uses-all" -> first.dispatch(request)
                isFull.get() -> MockResponse.Builder().code(503).build()
                else -> second.dispatch(request)
            }
        }
        val settings = DownloadSettings(defaultThreadCount = CONNECTIONS, maxDownloadRetryCount = 1)
        withDownload("uses-all", server, settings) { manager, firstId ->
            val link = manager.getDownloadList().single().link.replace("uses-all", "waits")
            val secondId = manager.addDownload(downloadOf(link, "waits"))
            manager.resume(secondId, ResumedBy(Queue(1)))
            suspend fun statusOf(id: Long) = manager.getDownloadList().single { it.id == id }.status

            eventually(20.seconds) { statusOf(firstId) shouldBe DownloadStatus.Completed }
            statusOf(secondId) shouldNotBe DownloadStatus.Error
            isFull.set(false)
            eventually(10.seconds) { statusOf(secondId) shouldBe DownloadStatus.Completed }
        }
        folder.resolve("waits").readBytes().contentEquals(content) shouldBe true
    }

    test("a file started by the user waits for a busy server without showing its window again and again") {
        val first = RangeServer(content) { _, _, response -> response.limitedTo(MB / 4) }
        val second = RangeServer(content)
        val isFull = AtomicBoolean(true)
        val server = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.url.encodedPath == "/first" -> first.dispatch(request)
                isFull.get() -> MockResponse.Builder().code(503).build()
                else -> second.dispatch(request)
            }
        }
        withDownload("first", server, withRetries) { manager, firstId ->
            val link = manager.getDownloadList().single().link.replace("first", "second")
            val secondId = manager.addDownload(downloadOf(link, "second"))
            suspend fun statusOf(id: Long) = manager.getDownloadList().single { it.id == id }.status
            val attempts = Collections.synchronizedList(mutableListOf<Boolean?>())
            manager.scope.launch(start = CoroutineStart.UNDISPATCHED) {
                manager.listOfJobsEvents.filterIsInstance<DownloadManagerEvents.OnJobStarting>()
                    .filter { it.downloadItem.id == secondId }
                    .collect { attempts += it.context[ResumingInfo]?.isFirstAttempt }
            }
            eventually(5.seconds) { manager.getJobStatusOf(firstId) shouldBe DownloadJobStatus.Downloading }
            manager.resume(secondId, ResumedBy(User))

            eventually(20.seconds) { statusOf(firstId) shouldBe DownloadStatus.Completed }
            // the server needs some time to notice it, a file which waited so long must not fail for that
            val triesBefore = attempts.size
            eventually(10.seconds) {
                attempts.size shouldBeGreaterThan triesBefore
                (manager.getJobStatusOf(secondId) is DownloadJobStatus.Retrying) shouldBe true
            }
            isFull.set(false)
            eventually(10.seconds) { statusOf(secondId) shouldBe DownloadStatus.Completed }
            attempts.size shouldBeGreaterThan 2
            attempts.count { it == true } shouldBe 1
        }
    }

    test("downloads which receive nothing do not wait for each other") {
        val server = RangeServer(content) { _, _, _ -> MockResponse.Builder().code(503) }
        val settings = DownloadSettings(defaultThreadCount = CONNECTIONS, maxDownloadRetryCount = 0)
        withDownload("refused", server, settings) { manager, _ ->
            val link = manager.getDownloadList().single().link.replace("refused", "refused too")
            val otherId = manager.addDownload(downloadOf(link, "refused too"))
            // each of them is active when the other one fails
            delay(5.seconds)
            manager.resume(otherId)
            eventually(20.seconds) {
                manager.getDownloadList().map { it.status }.toSet() shouldBe setOf(DownloadStatus.Error)
            }
        }
    }

    test("a wrong link shows its error at once, even after a wait for a busy server") {
        val isBusy = AtomicBoolean(true)
        val first = RangeServer(content) { _, _, response -> response.limitedTo(MB / 8) }
        val server = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.url.encodedPath == "/busy") first.dispatch(request)
                else MockResponse.Builder().code(503).build()
        }
        withDownload("busy", server, withRetries) { manager, firstId ->
            val link = manager.getDownloadList().single().link.replace("busy", "changed")
            val secondId = manager.addDownload(downloadOf(link, "changed"))
            eventually(5.seconds) { manager.getJobStatusOf(firstId) shouldBe DownloadJobStatus.Downloading }
            manager.resume(secondId, ResumedBy(User))
            eventually(5.seconds) { (manager.getJobStatusOf(secondId) is DownloadJobStatus.Retrying) shouldBe true }

            manager.pause(secondId)
            // nobody listens there
            val port = ServerSocket(0).use { it.localPort }
            manager.updateDownloadItem(secondId, null) { it.link = "http://127.0.0.1:$port/changed" }
            manager.resume(secondId, ResumedBy(User))
            eventually(5.seconds) {
                manager.getDownloadList().single { it.id == secondId }.status shouldBe DownloadStatus.Error
            }
        }
    }

    test("what a part learns about a slow server is used for the next ones") {
        // only the beginning of the file is ready, and it is so slow that the other connections help it at the end
        val server = RangeServer(content) { _, range, response ->
            if (range.first == 0L) response.limitedTo(100 * 1024) else response.headersDelay(4, TimeUnit.SECONDS)
        }
        download("slow disk", server)

        val requestsOfEachPart = server.ranges.groupBy { it.first }.values.map { it.size }
        requestsOfEachPart.size shouldBeGreaterThan CONNECTIONS
        requestsOfEachPart.count { it > 1 } shouldBeLessThanOrEqual CONNECTIONS - 1
    }

    test("a server which gives only the whole file") {
        download("whole", RangeServer(content, acceptsRanges = false))
    }

    test("a paused file starts again from its beginning when the server can't continue it") {
        var isSlow = true
        val wholeFile = RangeServer(content, acceptsRanges = false)
        val server = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val response = wholeFile.dispatch(request)
                return if (isSlow) response.newBuilder().limitedTo(300 * 1024).build() else response
            }
        }
        withDownload("restarted", server) { manager, id ->
            val job = manager.downloadJobs.single() as HttpDownloadJob
            fun writer() = job.getParts().singleOrNull()?.let { job.getDestination().returnIfAlreadyHaveWriter(it.getID()) }
            // an old writer is only forgotten when the processor is busy, and not each time
            repeat(20) {
                eventually(10.seconds) { writer() shouldNotBe null }
                keepProcessorBusy(200.milliseconds)
                manager.pause(id)
                // it would go on from its old place in the file, which starts again from its beginning
                writer() shouldBe null
                manager.resume(id)
            }
            manager.pause(id)
            isSlow = false
            manager.resume(id)
            manager.awaitCompletion("restarted")
        }
    }

    test("a server which does not give the length of the parts") {
        val server = RangeServer(content) { _, range, response ->
            val body = Buffer().write(content, range.first.toInt(), (range.last - range.first + 1).toInt())
            response.chunkedBody(body, 16 * 1024)
        }
        download("chunked", server)
        server.ranges.size shouldBeGreaterThanOrEqual CONNECTIONS
    }

    test("a pause does not wait for a silent connection, and the received bytes are not asked again") {
        var isStalled = true
        val server = RangeServer(content) { _, _, response ->
            if (isStalled) response.onResponseBody(SocketEffect.Stall) else response
        }
        withDownload("pause", server) { manager, id ->
            eventually(10.seconds) {
                manager.downloadJobs.single().getDownloadedSize() shouldBeGreaterThan 2L * MB
            }
            measureTime { manager.pause(id) } shouldBeLessThan 2.seconds
            manager.status() shouldBe DownloadStatus.Paused
            val received = manager.downloadJobs.single().getDownloadedSize()

            // what the disk already has is also known after a restart of the app, even if nothing more can be saved
            val restarted = createManager("pause", DownloadSettings(), manager.dlListDb, manager.partListDb)
            restarted.boot()
            restarted.downloadJobs.single().run {
                boot()
                restoreState()
                getDownloadedSize() shouldBe received
                close()
            }
            restarted.scope.cancel()

            isStalled = false
            server.ranges.clear()
            manager.resume(id)
            manager.awaitCompletion("pause")

            val asked = BitSet(content.size)
            server.ranges.forEach { asked.set(it.first.toInt(), it.last.toInt() + 1) }
            asked.cardinality() shouldBe content.size - received
        }
    }

    test("the number of connections can change during the download") {
        val settings = DownloadSettings(defaultThreadCount = 1)
        val server = RangeServer(content) { _, _, response -> response.limitedTo(MB) }
        withDownload("change", server, settings) { manager, _ ->
            eventually(5.seconds) { manager.downloadJobs.single().getDownloadedSize() shouldBeGreaterThan 0 }
            server.ranges.size shouldBeLessThanOrEqual 1
            settings.defaultThreadCount = CONNECTIONS
            manager.reloadSetting()
            eventually(3.seconds) { server.ranges.size shouldBeGreaterThanOrEqual CONNECTIONS }
            settings.defaultThreadCount = 1
            manager.reloadSetting()
            manager.awaitCompletion("change")
        }
    }

    test("a download which is started several times at once starts only once") {
        val rounds = 20
        val starters = 8
        val server = RangeServer(content) { _, _, response -> response.onResponseStart(SocketEffect.Stall) }
        withDownload("together", server) { manager, _ ->
            val job = manager.downloadJobs.single()
            val events = manager.recordEvents()
            repeat(rounds) {
                job.pause()
                val barrier = CyclicBarrier(starters)
                coroutineScope {
                    repeat(starters) {
                        launch(Dispatchers.IO) {
                            barrier.await()
                            job.resume()
                        }
                    }
                }
            }
            eventually(5.seconds) {
                events.count { it is DownloadManagerEvents.OnJobStarted } shouldBeGreaterThanOrEqual rounds
            }
            events.count { it is DownloadManagerEvents.OnJobStarting } shouldBe rounds
        }
    }

    test("a pause during the connection is announced only once") {
        val isSilent = AtomicBoolean(false)
        val silent = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse.Builder().onResponseStart(SocketEffect.Stall).build()
        }
        val slow = RangeServer(content) { _, _, response -> response.limitedTo(MB / 4) }
        withDownload("connecting", changingServer(slow, silent, isSilent)) { manager, id ->
            manager.pause(id)
            isSilent.set(true)
            val events = manager.recordEvents()
            manager.scope.launch { manager.resume(id) }
            eventually(5.seconds) { manager.getJobStatusOf(id) shouldBe DownloadJobStatus.Resuming }

            manager.pause(id)
            // enough for a second announcement
            delay(1.seconds)
            events.count { it is DownloadManagerEvents.OnJobCanceled } shouldBe 1
            manager.status() shouldBe DownloadStatus.Paused
        }
    }

    test("a failure noticed at the instant of a pause does not start the download again") {
        val server = RangeServer(content) { _, _, response -> response.limitedTo(MB / 4) }
        withDownload("late failure", server) { manager, id ->
            val job = manager.downloadJobs.single() as HttpDownloadJob
            manager.pause(id)
            val events = manager.recordEvents()

            job.retry(isInFirstResume = false)
            delay(RetryDelays.after(0) + 1.seconds)
            job.status.value.shouldBeInstanceOf<DownloadJobStatus.Canceled>()
            events.none { it is DownloadManagerEvents.OnJobStarting } shouldBe true
        }
    }

    test("a download which is renamed while it runs is saved as paused") {
        val server = RangeServer(content) { _, _, response -> response.limitedTo(MB / 4) }
        withDownload("old name", server) { manager, id ->
            manager.status() shouldBe DownloadStatus.Downloading
            manager.updateDownloadItem(id, null) { it.name = "new name" }
            manager.status() shouldBe DownloadStatus.Paused
        }
    }

    test("a download can be restarted when the server does not accept ranges anymore") {
        val hasChanged = AtomicBoolean(false)
        val server = changingServer(
            before = RangeServer(content) { _, _, response -> response.limitedTo(MB / 4) },
            after = RangeServer(content, acceptsRanges = false),
            hasChanged = hasChanged,
        )
        withDownload("restarted", server) { manager, id ->
            manager.pause(id)
            hasChanged.set(true)
            manager.resume(id)
            eventually(5.seconds) { manager.status() shouldBe DownloadStatus.Error }

            manager.reset(id)
            manager.resume(id)
            manager.awaitCompletion("restarted")
        }
    }

    test("a download restarted while it runs does not go on from its old place in the file") {
        var isSlow = true
        val wholeFile = RangeServer(content, acceptsRanges = false)
        val server = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val response = wholeFile.dispatch(request)
                return if (isSlow) response.newBuilder().limitedTo(300 * 1024).build() else response
            }
        }
        withDownload("restarted while running", server) { manager, id ->
            val job = manager.downloadJobs.single() as HttpDownloadJob
            // the only part starts at the beginning of the file, before and after the restart
            fun writer() = job.getDestination().returnIfAlreadyHaveWriter(0)
            repeat(20) {
                eventually(10.seconds) { writer() shouldNotBe null }
                keepProcessorBusy(200.milliseconds)
                manager.reset(id)
                writer() shouldBe null
                manager.resume(id)
            }
            manager.reset(id)
            isSlow = false
            manager.resume(id)
            manager.awaitCompletion("restarted while running")
        }
    }

    test("an empty file is downloaded, even if the server refuses every range of it") {
        val server = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse(code = if (request.headers["range"] == null) 200 else 416)
        }
        withDownload("empty", server) { manager, _ ->
            eventually(5.seconds) { manager.status() shouldBe DownloadStatus.Completed }
            manager.getDownloadList().single().contentLength shouldBe 0
            folder.resolve("empty").exists() shouldBe true
            folder.resolve("empty").length() shouldBe 0
        }
    }
})
