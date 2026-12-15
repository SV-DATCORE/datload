package com.svdatcore.datload.desktop.youtube.tools

import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

sealed interface ToolboxState {
    data object Unknown : ToolboxState

    /**
     * @property toInstall what the application can fetch by itself
     * @property notProvided what the user has to install, for example with a package manager
     */
    data class Missing(
        val toInstall: List<ToolPackage>,
        val notProvided: List<YouTubeTool>,
        val lastError: String? = null,
    ) : ToolboxState {
        val approximateBytes: Long get() = toInstall.sumOf { it.approximateBytes }
    }

    data class Installing(
        val tool: YouTubeTool,
        val receivedBytes: Long,
        val totalBytes: Long,
    ) : ToolboxState

    data class Ready(val tools: YouTubeTools) : ToolboxState
}

/**
 * Gathers what YouTube downloads need: the copies installed by the application first, then the user's own programs.
 * Nothing is installed until [install] is called.
 */
class YouTubeToolbox(
    private val catalog: ToolCatalog,
    private val installer: ToolInstallation,
    private val finder: InstalledProgramFinder,
    private val now: () -> Long = System::currentTimeMillis,
    private val isPresent: (File) -> Boolean = File::isFile,
) {
    private val _state = MutableStateFlow<ToolboxState>(ToolboxState.Unknown)
    val state: StateFlow<ToolboxState> = _state.asStateFlow()
    private val lock = Mutex()

    @Volatile
    private var lastUpdateAttempt: Long? = null

    suspend fun refresh() = lock.withLock {
        _state.value = inspect()
    }

    suspend fun install() = lock.withLock {
        val missing = inspect() as? ToolboxState.Missing
        try {
            missing?.toInstall?.forEach { toolPackage ->
                _state.value = ToolboxState.Installing(toolPackage.tool, 0, toolPackage.approximateBytes)
                installer.install(toolPackage) { received, total ->
                    _state.value = ToolboxState.Installing(toolPackage.tool, received, total)
                }
            }
            _state.value = inspect()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = withError(e)
        } finally {
            // cancelled in the middle of an installation
            if (_state.value is ToolboxState.Installing) _state.value = ToolboxState.Unknown
        }
    }

    suspend fun requireTools(): YouTubeTools = lock.withLock {
        if (!isStillReady()) _state.value = inspect()
        updateYtDlpIfOld()
        when (val state = _state.value) {
            is ToolboxState.Ready -> state.tools
            else -> throw YouTubeException(
                YouTubeFailure.MISSING_COMPONENTS,
                "The components needed for YouTube are not installed",
            )
        }
    }

    /**
     * an antivirus may have removed a program since the last time
     */
    private fun isStillReady(): Boolean {
        val tools = (_state.value as? ToolboxState.Ready)?.tools ?: return false
        return listOf(tools.ytDlp, tools.ffmpeg, tools.jsRuntime.executable).all(isPresent)
    }

    /**
     * YouTube changes often: an old yt-dlp stops working. Only the copy installed by the application is updated.
     */
    private suspend fun updateYtDlpIfOld() {
        val toolPackage = catalog.packageOf(YouTubeTool.YT_DLP) ?: return
        val installed = withContext(Dispatchers.IO) { installer.find(toolPackage) } ?: return
        val lastCheck = maxOf(installed.checkedAt, lastUpdateAttempt ?: Long.MIN_VALUE)
        if (now() - lastCheck < UPDATE_INTERVAL_MILLIS) return
        val previousAttempt = lastUpdateAttempt
        lastUpdateAttempt = now()
        try {
            installer.updateIfNeeded(toolPackage)
            _state.value = inspect()
        } catch (e: CancellationException) {
            lastUpdateAttempt = previousAttempt
            throw e
        } catch (e: Exception) {
            System.err.println("yt-dlp could not be updated, the installed version is used: ${e.message}")
        }
    }

    private suspend fun withError(error: Exception): ToolboxState {
        val message = error.message ?: error.javaClass.simpleName
        return when (val state = inspect()) {
            is ToolboxState.Missing -> state.copy(lastError = message)
            else -> state
        }
    }

    private suspend fun inspect(): ToolboxState = withContext(Dispatchers.IO) {
        val ytDlp = installed(YouTubeTool.YT_DLP) ?: finder.findYtDlp()
        val ffmpeg = installed(YouTubeTool.FFMPEG) ?: finder.findFfmpeg()
        val runtime = installed(YouTubeTool.JS_RUNTIME)?.let { JsRuntime(JsRuntime.Kind.DENO, it) }
            ?: finder.findJsRuntime()
        if (ytDlp != null && ffmpeg != null && runtime != null) {
            return@withContext ToolboxState.Ready(YouTubeTools(ytDlp, ffmpeg, runtime))
        }
        val missing = listOfNotNull(
            YouTubeTool.YT_DLP.takeIf { ytDlp == null },
            YouTubeTool.FFMPEG.takeIf { ffmpeg == null },
            YouTubeTool.JS_RUNTIME.takeIf { runtime == null },
        )
        ToolboxState.Missing(
            toInstall = missing.mapNotNull(catalog::packageOf),
            notProvided = missing.filter { catalog.packageOf(it) == null },
        )
    }

    private fun installed(tool: YouTubeTool) = catalog.packageOf(tool)?.let(installer::find)?.executable

    companion object {
        const val UPDATE_INTERVAL_MILLIS = 3L * 24 * 60 * 60 * 1000
    }
}
