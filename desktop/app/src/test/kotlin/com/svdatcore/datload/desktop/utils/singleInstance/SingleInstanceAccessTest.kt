package com.svdatcore.datload.desktop.utils.singleInstance

import com.svdatcore.datload.desktop.utils.singleInstance.service.ISingleInstanceService
import com.svdatcore.datload.desktop.utils.singleInstance.service.SingleInstanceServiceImpl
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import kotlinx.rpc.krpc.ktor.server.Krpc
import kotlinx.rpc.krpc.ktor.server.rpc
import kotlinx.rpc.krpc.serialization.json.json
import kotlinx.rpc.withService
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.Path.Companion.toOkioPath
import kotlin.time.Duration.Companion.seconds

private const val SECRET = "secret-of-the-running-app"

/** @return the answer to a connection opened the way a web page does it: 101 when it is accepted */
private suspend fun connectLikeAPage(port: Int, headers: Map<String, String>): Int? {
    val status = CompletableDeferred<Int?>()
    val client = OkHttpClient()
    val request = Request.Builder()
        .url("ws://127.0.0.1:$port/single-instance")
        .apply { headers.forEach { (name, value) -> header(name, value) } }
        .build()
    client.newWebSocket(request, object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            status.complete(response.code)
            webSocket.cancel()
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            status.complete(response?.code)
        }
    })
    return withTimeout(10.seconds) { status.await() }
}

class SingleInstanceAccessTest : FunSpec({
    val server = embeddedServer(CIO, port = 0, host = "127.0.0.1") { setupKtorKRpcServer(SECRET) }
    var port = 0

    beforeSpec {
        server.start(wait = false)
        port = server.engine.resolvedConnectors().first().port
    }
    afterSpec { server.stop(0, 0) }

    test("the other programs of Datload can talk to the app") {
        getKtorClient().use { client ->
            val service = client.getRpcClient(port, SECRET).withService<ISingleInstanceService>()
            withTimeout(10.seconds) { service.isReady() } shouldBe false
        }
    }

    context("nothing that runs in a browser can control the app") {
        withData(
            nameFn = { it.toString() },
            mapOf("Origin" to "https://website.example"),
            mapOf("Origin" to "null"),
            mapOf("Origin" to "chrome-extension://olldjghhmikjjinkpcfbdhfoneocclhh"),
            mapOf("Origin" to "moz-extension://5f0c1c4c-6f0f-4b3e-8a53-0d0f0a4f1f10"),
            mapOf("Host" to "website.example"),
        ) { headers ->
            connectLikeAPage(port, headers + (SINGLE_INSTANCE_SECRET_HEADER to SECRET)) shouldBe 403
        }
    }

    context("another account of this computer can reach the port, but does not know the secret") {
        withData(
            nameFn = { it.toString() },
            emptyMap(),
            mapOf(SINGLE_INSTANCE_SECRET_HEADER to ""),
            mapOf(SINGLE_INSTANCE_SECRET_HEADER to "secret-of-another-run"),
        ) { headers ->
            connectLikeAPage(port, headers) shouldBe 403
        }
        connectLikeAPage(port, mapOf(SINGLE_INSTANCE_SECRET_HEADER to SECRET)) shouldBe 101
    }
})

class SingleInstanceServerTest : FunSpec({
    val folder = tempdir()
    val portFile = folder.resolve("app.port")
    val secretFile = folder.resolve("app.secret")
    val instance = SingleInstanceServer(portFile.toOkioPath(), secretFile.toOkioPath())

    suspend fun isReady() = withTimeout(10.seconds) { instance.singleInstanceService().useService { it.isReady() } }

    afterTest {
        portFile.delete()
        secretFile.delete()
    }

    test("the programs of the same version find the running app with its files") {
        // what an app that crashed leaves behind
        portFile.writeText("1")
        secretFile.writeText("secret-of-the-crashed-app")

        instance.start()
        try {
            secretFile.readText() shouldNotBe "secret-of-the-crashed-app"
            isReady() shouldBe false
            connectLikeAPage(portFile.readText().toInt(), emptyMap()) shouldBe 403
        } finally {
            instance.stop()
        }
    }

    test("nothing is left when the app stops") {
        instance.start()
        val port = portFile.readText().toInt()

        instance.stop()

        portFile.exists() shouldBe false
        secretFile.exists() shouldBe false
        // null: nobody answers any more
        connectLikeAPage(port, emptyMap()) shouldBe null
    }

    test("an older version of the app is still found, it has no secret") {
        val olderApp = embeddedServer(CIO, port = 0, host = "127.0.0.1") {
            install(Krpc) { serialization { json() } }
            routing {
                rpc("single-instance") { registerService<ISingleInstanceService> { SingleInstanceServiceImpl() } }
            }
        }
        olderApp.start(wait = false)
        try {
            portFile.writeText(olderApp.engine.resolvedConnectors().first().port.toString())
            isReady() shouldBe false
        } finally {
            olderApp.stop(0, 0)
        }
    }
})
