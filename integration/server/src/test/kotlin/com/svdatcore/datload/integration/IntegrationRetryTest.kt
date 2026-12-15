package com.svdatcore.datload.integration

import com.svdatcore.datload.integration.model.AddDownloadsFromIntegration
import com.svdatcore.datload.integration.model.ApiQueueModel
import com.svdatcore.datload.integration.model.NewDownloadTask
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private object SilentHandler : IntegrationHandler {
    override suspend fun addDownloadByGui(request: AddDownloadsFromIntegration) = Unit
    override fun listQueues(): List<ApiQueueModel> = emptyList()
    override suspend fun addDownload(task: NewDownloadTask): Long = 1
}

private fun occupyPort(port: Int = 0) = ServerSocket(port, 1, InetAddress.getByName("127.0.0.1"))

private fun settingsFor(port: Int) = IntegrationSettings(
    port = port,
    apiKeyEnforced = false,
    apiKey = null,
    extensionOrigins = emptyList(),
)

private fun ping(port: Int): String {
    val request = Request.Builder().url("http://127.0.0.1:$port/ping").post("".toRequestBody()).build()
    return OkHttpClient().newCall(request).execute().use { it.body.string() }
}

class IntegrationRetryTest : FunSpec({
    lateinit var scope: CoroutineScope
    lateinit var integration: Integration
    lateinit var results: CopyOnWriteArrayList<IntegrationResult>

    beforeTest {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        integration = Integration(SilentHandler, scope, Json, debugMode = false, retryDelay = 50.milliseconds)
        results = CopyOnWriteArrayList()
        integration.integrationStatus.onEach { results += it }.launchIn(scope)
        integration.boot()
    }

    afterTest {
        scope.cancel()
    }

    test("starts by itself when the other program releases the port") {
        val otherProgram = occupyPort()
        val port = otherProgram.localPort
        integration.enable(settingsFor(port))
        eventually(5.seconds) { integration.integrationStatus.value.shouldBeInstanceOf<IntegrationResult.Fail>() }

        otherProgram.close()

        eventually(5.seconds) { integration.integrationStatus.value shouldBe IntegrationResult.Success(port) }
        ping(port) shouldBe "pong"
    }

    test("reports the problem only once") {
        occupyPort().use { otherProgram ->
            integration.enable(settingsFor(otherProgram.localPort))
            eventually(5.seconds) { results.filterIsInstance<IntegrationResult.Fail>() shouldHaveSize 1 }
            delay(500)
            results.filterIsInstance<IntegrationResult.Fail>() shouldHaveSize 1
        }
    }

    test("another port is used at once") {
        val freePort = occupyPort().use { it.localPort }
        occupyPort().use { otherProgram ->
            integration.enable(settingsFor(otherProgram.localPort))
            eventually(5.seconds) { integration.integrationStatus.value.shouldBeInstanceOf<IntegrationResult.Fail>() }

            integration.enable(settingsFor(freePort))

            eventually(5.seconds) { integration.integrationStatus.value shouldBe IntegrationResult.Success(freePort) }
            ping(freePort) shouldBe "pong"
        }
    }

    test("releases the port when the app stops") {
        val port = occupyPort().use { it.localPort }
        integration.enable(settingsFor(port))
        eventually(5.seconds) { integration.integrationStatus.value shouldBe IntegrationResult.Success(port) }

        scope.cancel()

        eventually(5.seconds) { occupyPort(port).close() }
    }

    test("stops trying when it is disabled") {
        val otherProgram = occupyPort()
        val port = otherProgram.localPort
        integration.enable(settingsFor(port))
        eventually(5.seconds) { integration.integrationStatus.value.shouldBeInstanceOf<IntegrationResult.Fail>() }
        integration.disable()
        eventually(5.seconds) { integration.integrationStatus.value shouldBe IntegrationResult.Inactive }

        otherProgram.close()
        delay(300)

        integration.integrationStatus.value shouldBe IntegrationResult.Inactive
        occupyPort(port).close()
    }
})
