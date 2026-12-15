package com.svdatcore.datload.desktop.youtube.ytdlp

import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.desktop.youtube.link.YouTubeLink
import com.svdatcore.datload.desktop.youtube.metadata.MediaHostFallback
import com.svdatcore.datload.desktop.youtube.metadata.YouTubeVideoInfo
import com.svdatcore.datload.desktop.youtube.metadata.YouTubeVideoInfoParser
import com.svdatcore.datload.desktop.youtube.tools.YouTubeTools
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

sealed interface YouTubeDownloadEvent {
    data class Transferring(val downloadedBytes: Long, val totalBytes: Long?) : YouTubeDownloadEvent
    data object Converting : YouTubeDownloadEvent
    data class Finished(val file: File) : YouTubeDownloadEvent
}

interface YouTubeEngine {
    suspend fun fetchInfo(link: YouTubeLink): YouTubeVideoInfo

    /**
     * the next [fetchInfo] or [download] asks YouTube again, its addresses may have expired
     */
    suspend fun forget(link: YouTubeLink)

    /**
     * @param workFolder keeps the partial files, giving the same one again resumes the download
     * @param speedLimit bytes per second, 0 for no limit
     */
    fun download(
        link: YouTubeLink,
        format: YouTubeFormat,
        workFolder: File,
        speedLimit: Long,
    ): Flow<YouTubeDownloadEvent>
}

class YtDlpEngine(
    private val tools: suspend () -> YouTubeTools,
    private val runner: CommandRunner,
    private val isReachable: (host: String) -> Boolean,
    private val environment: suspend () -> Map<String, String>,
    private val now: () -> Long = System::currentTimeMillis,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val requestTimeout: Duration = 2.minutes,
) : YouTubeEngine {
    private data class KnownVideo(val info: YouTubeVideoInfo, val json: String, val at: Long)

    private val lock = Mutex()
    private val requests = Semaphore(MAX_REQUESTS)
    private var knownVideos: Map<String, KnownVideo> = emptyMap()
    private var pendingVideos: Map<String, Deferred<KnownVideo>> = emptyMap()

    override suspend fun fetchInfo(link: YouTubeLink): YouTubeVideoInfo = load(link).info

    override suspend fun forget(link: YouTubeLink) = lock.withLock {
        knownVideos = knownVideos - link.videoId
    }

    override fun download(
        link: YouTubeLink,
        format: YouTubeFormat,
        workFolder: File,
        speedLimit: Long,
    ): Flow<YouTubeDownloadEvent> = flow {
        val video = load(link)
        if (video.info.isLive) throw YouTubeException(YouTubeFailure.LIVE, "Live streams can't be downloaded")
        val variables = environment()
        val infoFile = workFolder.apply { mkdirs() }.resolve(INFO_FILE)
        infoFile.writeText(prepareInfo(video.json, variables))
        val command = YtDlpArguments.download(tools(), format, infoFile, workFolder, speedLimit)

        var reader = DownloadOutputReader()
        start(command, variables).collect { event ->
            val (next, news) = reader.read(event)
            reader = next
            news?.let { emit(it) }
        }
        emit(YouTubeDownloadEvent.Finished(reader.result(workFolder)))
    }.flowOn(Dispatchers.IO)

    private fun start(command: List<String>, variables: Map<String, String>): Flow<CommandEvent> {
        return runner.run(command, variables).catch { error ->
            if (error !is ProgramStartException) throw error
            throw YouTubeException(YouTubeFailure.COMPONENT_BLOCKED, error.message.orEmpty(), error)
        }
    }

    private fun prepareInfo(json: String, variables: Map<String, String>): String {
        val withWorkingHosts = if (ProxyEnvironment.hasProxy(variables)) json else MediaHostFallback(isReachable).apply(json)
        return InfoFile.withoutPageAddress(withWorkingHosts)
    }

    /**
     * A request takes a few seconds and goes on when its caller leaves: changing the format asks again for the same video.
     */
    private suspend fun load(link: YouTubeLink): KnownVideo {
        val request = lock.withLock {
            val known = knownVideos[link.videoId]
            if (known != null && now() - known.at <= INFO_LIFETIME_MILLIS) return known
            pendingVideos[link.videoId] ?: startRequest(link).also { pendingVideos = pendingVideos + (link.videoId to it) }
        }
        return request.await()
    }

    private fun startRequest(link: YouTubeLink): Deferred<KnownVideo> = scope.async {
        try {
            val json = requests.withPermit { requestInfo(link) }
            KnownVideo(YouTubeVideoInfoParser.parse(json), json, now()).also { remember(link, it) }
        } finally {
            withContext(NonCancellable) { lock.withLock { pendingVideos = pendingVideos - link.videoId } }
        }
    }

    private suspend fun remember(link: YouTubeLink, video: KnownVideo) = lock.withLock {
        val others = (knownVideos - link.videoId).entries.sortedBy { it.value.at }.takeLast(MAX_KNOWN_VIDEOS - 1)
        knownVideos = others.associate { it.toPair() } + (link.videoId to video)
    }

    private suspend fun requestInfo(link: YouTubeLink): String {
        // not part of the timeout: it may download an update
        val command = YtDlpArguments.metadata(tools(), link)
        val variables = environment()
        return withTimeoutOrNull(requestTimeout) { readInfo(command, variables) }
            ?: throw YouTubeException(YouTubeFailure.NETWORK, "YouTube did not answer within $requestTimeout")
    }

    private suspend fun readInfo(
        command: List<String>,
        variables: Map<String, String>,
    ): String = withContext(Dispatchers.IO) {
        var json: String? = null
        var errors = emptyList<String>()
        var exitCode = -1
        start(command, variables).collect { event ->
            when (event) {
                is CommandEvent.Exit -> exitCode = event.code
                is CommandEvent.Line -> when {
                    event.isError -> errors = (errors + event.text).takeLast(MAX_ERROR_LINES)
                    event.text.startsWith("{") -> json = event.text
                }
            }
        }
        json?.takeIf { exitCode == 0 } ?: throw YtDlpErrorClassifier.classify(errors, exitCode)
    }

    companion object {
        const val INFO_LIFETIME_MILLIS = 20L * 60 * 1000
        const val INFO_FILE = "info.json"
        internal const val MAX_ERROR_LINES = 50

        // each request starts a program and a JavaScript runtime
        private const val MAX_REQUESTS = 3

        // the answers are heavy, about 500 KB each
        private const val MAX_KNOWN_VIDEOS = 8
    }
}
