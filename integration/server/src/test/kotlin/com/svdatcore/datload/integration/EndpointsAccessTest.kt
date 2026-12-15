package com.svdatcore.datload.integration

import com.svdatcore.datload.integration.model.AddDownloadsFromIntegration
import com.svdatcore.datload.integration.model.ApiQueueModel
import com.svdatcore.datload.integration.model.NewDownloadTask
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.CopyOnWriteArrayList

private const val DATLOAD_EXTENSION = "chrome-extension://olldjghhmikjjinkpcfbdhfoneocclhh"
private const val API_KEY = "0123456789abcdef"
private const val SILENT_DOWNLOAD =
    """{"items":[{"type":"http","link":"https://site.example/a.zip"}],"options":{"silentAdd":true,"silentStart":true}}"""

private class RecordingHandler : IntegrationHandler {
    val additions = CopyOnWriteArrayList<AddDownloadsFromIntegration>()
    val headlessTasks = CopyOnWriteArrayList<NewDownloadTask>()

    override suspend fun addDownloadByGui(request: AddDownloadsFromIntegration) {
        additions += request
    }

    override fun listQueues(): List<ApiQueueModel> = listOf(ApiQueueModel(0, "Main"))

    override suspend fun addDownload(task: NewDownloadTask): Long {
        headlessTasks += task
        return 1
    }
}

private fun rawPost(body: String, origin: String? = null): String = listOfNotNull(
    "POST /add HTTP/1.1",
    "Host: localhost",
    origin?.let { "Origin: $it" },
    "Content-Type: text/plain",
    "Content-Length: ${body.toByteArray().size}",
).joinToString("\r\n", postfix = "\r\n\r\n$body")

/** Sends the parts on one connection, with a pause between them, and @return the status of every answer. */
private fun sendOnOneConnection(port: Int, parts: List<String>): List<Int> = Socket("127.0.0.1", port).use { socket ->
    socket.soTimeout = 1_000
    val received = StringBuilder()
    val buffer = ByteArray(8_192)
    parts.forEach { part ->
        try {
            socket.getOutputStream().write(part.toByteArray())
            while (true) {
                val count = socket.getInputStream().read(buffer)
                if (count < 0) break
                received.append(String(buffer, 0, count))
            }
        } catch (_: SocketTimeoutException) {
            // nothing more to read for now: go on with the next part
        } catch (_: SocketException) {
            // the server closed the connection, the next parts cannot reach it
        }
    }
    Regex("""HTTP/1\.1 (\d{3})""").findAll(received).map { it.groupValues[1].toInt() }.toList()
}

class EndpointsAccessTest : FunSpec({
    val handler = RecordingHandler()
    val client = OkHttpClient()
    val server = embeddedServer(CIO, port = 0, host = "127.0.0.1") {
        setupRouting(
            json = Json { ignoreUnknownKeys = true },
            integrationHandler = handler,
            settings = IntegrationSettings(
                port = 0,
                apiKeyEnforced = false,
                apiKey = API_KEY,
                // written with a final slash, like in the manifests of native messaging hosts
                extensionOrigins = listOf("$DATLOAD_EXTENSION/"),
            ),
        )
    }
    var port = 0

    beforeSpec {
        server.start(wait = false)
        port = server.engine.resolvedConnectors().first().port
    }
    afterSpec { server.stop(0, 0) }
    beforeTest {
        handler.additions.clear()
        handler.headlessTasks.clear()
    }

    fun post(path: String, headers: Map<String, String>, body: String = SILENT_DOWNLOAD): Int {
        val request = Request.Builder()
            .url("http://127.0.0.1:$port$path")
            .post(body.toRequestBody())
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .build()
        return client.newCall(request).execute().use { it.code }
    }

    context("websites cannot add downloads") {
        withData(
            nameFn = { "'$it'" },
            "https://website.example",
            "http://localhost:3000",
            "http://127.0.0.1",
            // sandboxed pages, local files and pages that hide where they come from
            "null",
            "",
            "chrome-extension://aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            "$DATLOAD_EXTENSION.website.example",
            "https://website.example/?$DATLOAD_EXTENSION",
            "https://moz-extension.example",
        ) { origin ->
            post("/add", mapOf("Origin" to origin)) shouldBe 403
            handler.additions.shouldBeEmpty()
        }
    }

    context("the extensions can add downloads") {
        withData(
            DATLOAD_EXTENSION,
            // Firefox gives a different address to the extension on every computer
            "moz-extension://5f0c1c4c-6f0f-4b3e-8a53-0d0f0a4f1f10",
        ) { origin ->
            post("/add", mapOf("Origin" to origin)) shouldBe 200
            handler.additions shouldHaveSize 1
        }
    }

    test("scripts and programs of the user can still add downloads") {
        post("/add", emptyMap()) shouldBe 200
        handler.additions shouldHaveSize 1
    }

    context("a website cannot hide behind a name that leads to this computer") {
        withData("website.example", "website.example:15151", "localhost.website.example", "127.0.0.1.website.example") { host ->
            post("/add", mapOf("Host" to host)) shouldBe 403
            handler.additions.shouldBeEmpty()
        }
    }

    context("every name of this computer is accepted") {
        withData("localhost", "LOCALHOST:15151", "127.0.0.1:15151", "[::1]:15151") { host ->
            post("/add", mapOf("Host" to host)) shouldBe 200
        }
    }

    test("every address of the server is protected") {
        val fromWebsite = mapOf("Origin" to "https://website.example", "X-Api-Key" to API_KEY)
        post("/ping", fromWebsite) shouldBe 403
        post("/start-headless-download", fromWebsite) shouldBe 403
        handler.headlessTasks.shouldBeEmpty()

        val queues = Request.Builder().url("http://127.0.0.1:$port/queues").header("Host", "website.example").build()
        client.newCall(queues).execute().use { it.code } shouldBe 403
    }

    context("a website cannot hide a second request inside a refused one") {
        val website = "https://website.example"
        val hidden = rawPost(SILENT_DOWNLOAD)
        val (head, body) = rawPost(hidden, website).split("\r\n\r\n", limit = 2)
        withData(
            mapOf(
                "sent at once" to listOf(rawPost(hidden, website)),
                "sent after the refusal" to listOf("$head\r\n\r\n", body),
                "after a long text" to listOf(rawPost(" ".repeat(300_000) + hidden, website)),
            )
        ) { parts ->
            sendOnOneConnection(port, parts) shouldBe listOf(403)
            handler.additions.shouldBeEmpty()
        }
    }

    test("a program can send several requests on one connection") {
        sendOnOneConnection(port, listOf(rawPost(SILENT_DOWNLOAD), rawPost(SILENT_DOWNLOAD))) shouldBe listOf(200, 200)
        handler.additions shouldHaveSize 2
    }

    test("the key of the API is still needed to download without any window") {
        val task = """{"downloadSource":{"type":"http","link":"https://site.example/a.zip"}}"""
        post("/start-headless-download", emptyMap(), task) shouldBe 401
        post("/start-headless-download", mapOf("X-Api-Key" to API_KEY), task) shouldBe 200
        handler.headlessTasks shouldHaveSize 1
    }
})
