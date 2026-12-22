package com.svdatcore.datload.integration

import com.svdatcore.datload.integration.model.AddDownloadsFromIntegration
import com.svdatcore.datload.integration.model.ApiQueueModel
import com.svdatcore.datload.integration.model.NewDownloadTask
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.serialization.json.Json
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.util.concurrent.CopyOnWriteArrayList

private const val API_KEY = "0123456789abcdef"

private data class Answer(val status: Int, val contentType: String?, val text: String)

private class HandlerWithFailures : IntegrationHandler {
    val additions = CopyOnWriteArrayList<AddDownloadsFromIntegration>()

    override suspend fun addDownloadByGui(request: AddDownloadsFromIntegration) {
        additions += request
    }

    override fun listQueues(): List<ApiQueueModel> = listOf(ApiQueueModel(0, "Main"))

    override suspend fun addDownload(task: NewDownloadTask): Long {
        // like DownloadManager does
        require(task.name != "a/b") { "name of new download is not valid: ${task.name}" }
        check(task.name != "broken") { "the app has a problem" }
        return 1
    }
}

private fun task(name: String) = """{"downloadSource":{"type":"http","link":"https://site.example/a"},"name":"$name"}"""

/** @return a valid request, filled with spaces until it has the given size */
private fun requestOfSize(size: Long): ByteArray {
    val request = """{"items":[{"type":"http","link":"https://site.example/a.zip"}]}""".toByteArray()
    return ByteArray(size.toInt()) { request.getOrElse(it) { ' '.code.toByte() } }
}

/** sent in chunks, because its size is not known */
private class BodyOfUnknownSize(private val bytes: ByteArray) : RequestBody() {
    override fun contentType(): MediaType? = null
    override fun writeTo(sink: BufferedSink) {
        sink.write(bytes)
    }
}

class EndpointsRequestTest : FunSpec({
    val handler = HandlerWithFailures()
    val client = OkHttpClient()
    val server = embeddedServer(CIO, port = 0, host = "127.0.0.1") {
        setupRouting(
            json = Json { ignoreUnknownKeys = true },
            integrationHandler = handler,
            settings = IntegrationSettings(
                port = 0,
                apiKeyEnforced = false,
                apiKey = API_KEY,
                extensionOrigins = emptyList(),
            ),
        )
    }
    var port = 0

    beforeSpec {
        server.start(wait = false)
        port = server.engine.resolvedConnectors().first().port
    }
    afterSpec { server.stop(0, 0) }
    beforeTest { handler.additions.clear() }

    fun send(path: String, body: RequestBody?): Answer {
        val request = Request.Builder()
            .url("http://127.0.0.1:$port$path")
            .header("X-Api-Key", API_KEY)
            .apply { if (body != null) post(body) }
            .build()
        return client.newCall(request).execute().use { Answer(it.code, it.header("Content-Type"), it.body.string()) }
    }

    fun post(path: String, body: String) = send(path, body.toRequestBody())

    test("the list of queues says that it is JSON") {
        val answer = send("/queues", body = null)
        answer.contentType.orEmpty() shouldStartWith "application/json"
        answer.text shouldBe """[{"id":0,"name":"Main"}]"""
    }

    context("a typo in the request is reported to its author") {
        withData("/add", "/start-headless-download") { path ->
            post(path, """{"items":[""").status shouldBe 400
            post(path, "").status shouldBe 400
            handler.additions.shouldBeEmpty()
        }
    }

    test("a download that can't be added because of its values is reported with the reason") {
        val answer = post("/start-headless-download", task(name = "a/b"))
        answer.status shouldBe 400
        answer.text shouldContain "name of new download is not valid: a/b"
    }

    test("a failure of the app stays an error of the server") {
        post("/start-headless-download", task(name = "broken")).status shouldBe 500
    }

    test("an empty list of downloads is refused") {
        post("/add", """{"items":[]}""").status shouldBe 400
        handler.additions.shouldBeEmpty()
    }

    context("a request that would fill the memory is refused") {
        val tooLarge = requestOfSize(MAX_BODY_SIZE + 1)
        val muchTooLarge = requestOfSize(MAX_BODY_SIZE * 3)
        withData(
            mapOf(
                "with its size" to tooLarge.toRequestBody(),
                "without its size" to BodyOfUnknownSize(tooLarge),
                "much larger, with its size" to muchTooLarge.toRequestBody(),
                "much larger, without its size" to BodyOfUnknownSize(muchTooLarge),
            )
        ) { body ->
            send("/add", body).status shouldBe 413
            handler.additions.shouldBeEmpty()
        }
    }

    test("a long list of links is accepted") {
        send("/add", BodyOfUnknownSize(requestOfSize(MAX_BODY_SIZE))).status shouldBe 200
        handler.additions.size shouldBe 1
    }

    test("the text is read with the charset of the request") {
        val request = """{"items":[{"type":"http","link":"https://site.example/a","suggestedName":"été"}]}"""
        listOf(Charsets.ISO_8859_1, Charsets.UTF_8).forEach { charset ->
            send("/add", request.toByteArray(charset).toRequestBody("text/plain; charset=$charset".toMediaType()))
            handler.additions.removeFirst().items.single().suggestedName shouldBe "été"
        }
    }
})
