package com.svdatcore.datload.desktop.utils.singleInstance

import com.svdatcore.datload.desktop.utils.singleInstance.service.IDefaultAppIPCService
import com.svdatcore.datload.desktop.utils.singleInstance.service.DefaultAppIPCServiceImpl
import com.svdatcore.datload.desktop.utils.singleInstance.service.SingleInstanceServiceImpl
import com.svdatcore.datload.desktop.utils.singleInstance.service.ISingleInstanceService
import com.svdatcore.datload.integration.refuseWebsites
import io.ktor.client.*
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.*
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.*
import io.ktor.server.response.respondText
import io.ktor.server.routing.*
import kotlinx.rpc.krpc.client.KrpcClient
import kotlinx.rpc.krpc.ktor.client.installKrpc
import kotlinx.rpc.krpc.ktor.client.rpc
import kotlinx.rpc.krpc.ktor.server.Krpc
import kotlinx.rpc.krpc.ktor.server.rpc
import kotlinx.rpc.krpc.serialization.json.json
import kotlinx.serialization.json.Json
import java.security.MessageDigest

private val json by lazy {
    Json
}
private const val SINGLE_INSTANCE_RPC_PATH = "single-instance"
internal const val SINGLE_INSTANCE_SECRET_HEADER = "X-Datload-Secret"

fun getKtorClient() = HttpClient(OkHttp) {
    installKrpc {
        serialization {
            json(json)
        }
    }
}

/** @param secret null when the running app is an older version, which has none */
fun HttpClient.getRpcClient(port: Int, secret: String?): KrpcClient {
    return rpc {
        // the address of the server: "localhost" could lead to another program, on the same port of ::1
        url("ws://127.0.0.1:$port/$SINGLE_INSTANCE_RPC_PATH")
        secret?.let { header(SINGLE_INSTANCE_SECRET_HEADER, it) }
    }
}

fun Application.setupKtorKRpcServer(secret: String) {
    // only for the other programs of Datload: nothing that runs in a browser, extensions included
    refuseWebsites { false }
    refuseCallersWithoutSecret(secret)
    install(Krpc) {
        serialization {
            json(json)
        }
    }
    routing {
        rpc(SINGLE_INSTANCE_RPC_PATH) {
            registerService<ISingleInstanceService> {
                SingleInstanceServiceImpl()
            }
            registerService<IDefaultAppIPCService> {
                DefaultAppIPCServiceImpl()
            }
        }
    }
}

/**
 * The other accounts of this computer can reach the port too, but they cannot read the file that contains [secret].
 */
private fun Application.refuseCallersWithoutSecret(secret: String) {
    intercept(ApplicationCallPipeline.Plugins) {
        val received = call.request.headers[SINGLE_INSTANCE_SECRET_HEADER].orEmpty()
        if (!MessageDigest.isEqual(received.toByteArray(), secret.toByteArray())) {
            call.respondText("Forbidden", status = HttpStatusCode.Forbidden)
            finish()
        }
    }
}



