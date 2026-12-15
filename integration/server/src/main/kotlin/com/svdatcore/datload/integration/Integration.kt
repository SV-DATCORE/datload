package com.svdatcore.datload.integration

import io.ktor.server.cio.*
import io.ktor.server.engine.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

sealed interface IntegrationResult {
    data object Inactive : IntegrationResult
    data class Fail(val throwable: Throwable) : IntegrationResult
    data class Success(val port: Int) : IntegrationResult
}

class Integration(
    val integrationHandler: IntegrationHandler,
    val scope: CoroutineScope,
    private val json: Json,
    val debugMode: Boolean,
    private val retryDelay: Duration = 30.seconds,
) {

    private val portFlow = MutableStateFlow<IntegrationSettings?>(null)
    val integrationStatus = MutableStateFlow<IntegrationResult>(IntegrationResult.Inactive)

    fun enable(settings: IntegrationSettings) {
        portFlow.update { settings }
    }

    fun disable() {
        portFlow.update { null }
    }

    fun boot() {
        scope.launch {
            try {
                portFlow.collectLatest { settings ->
                    if (settings == null) {
                        releaseServer()
                        integrationStatus.value = IntegrationResult.Inactive
                    } else {
                        startUntilSuccess(settings)
                    }
                }
            } finally {
                releaseServer()
            }
        }
    }

    /**
     * Another program can use the port for a moment, for example when the computer starts: so the app tries again until
     * the port is free, or until the settings change. Only the first failure is reported.
     */
    private suspend fun startUntilSuccess(settings: IntegrationSettings) {
        var isFailureReported = false
        while (true) {
            val failure = tryToStartServer(settings)
            if (failure == null) {
                integrationStatus.value = IntegrationResult.Success(settings.port)
                return
            }
            if (!isFailureReported) {
                integrationStatus.value = IntegrationResult.Fail(failure)
                isFailureReported = true
            }
            delay(retryDelay)
        }
    }

    /** @return why the server can't start, or null when it is started */
    private suspend fun tryToStartServer(settings: IntegrationSettings): Throwable? {
        releaseServer()
        return try {
            val newServer = createServer(settings)
            server = newServer
            withContext(Dispatchers.IO) { newServer.startMyServer() }
            null
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            // the server itself was cancelled because it can't start
            e
        } catch (e: Exception) {
            e
        }
    }

    @Volatile
    private var server: MyServer? = null

    private suspend fun releaseServer() {
        val oldServer = server ?: return
        server = null
        withContext(NonCancellable + Dispatchers.IO) {
            // a server that never started can refuse to stop, there is nothing more to release
            runCatching { oldServer.stopMyServer() }
        }
    }

    private fun createServer(settings: IntegrationSettings): MyServer {
        val server = embeddedServer(
            factory = CIO,
            port = settings.port,
            host = "127.0.0.1",
        ) {
            setupRouting(json, integrationHandler, settings)
        }
        return KtorServer(server)
    }
}
