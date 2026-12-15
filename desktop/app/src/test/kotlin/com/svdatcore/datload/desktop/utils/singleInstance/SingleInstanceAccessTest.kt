package com.svdatcore.datload.desktop.utils.singleInstance

import com.svdatcore.datload.desktop.utils.singleInstance.service.ISingleInstanceService
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import kotlinx.rpc.withService
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import kotlin.time.Duration.Companion.seconds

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
    val server = embeddedServer(CIO, port = 0, host = "127.0.0.1") { setupKtorKRpcServer() }
    var port = 0

    beforeSpec {
        server.start(wait = false)
        port = server.engine.resolvedConnectors().first().port
    }
    afterSpec { server.stop(0, 0) }

    test("the other programs of Datload can talk to the app") {
        getKtorClient().use { client ->
            val service = client.getRpcClient(port).withService<ISingleInstanceService>()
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
            connectLikeAPage(port, headers) shouldBe 403
        }
    }
})
