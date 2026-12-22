package com.svdatcore.datload.integration

import com.svdatcore.datload.integration.model.AddDownloadsFromIntegration
import com.svdatcore.datload.integration.model.ApiQueueModel
import com.svdatcore.datload.integration.model.NewDownloadTask
import io.ktor.http.BadContentTypeFormatException
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.apikey.apiKey
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.PayloadTooLargeException
import io.ktor.server.request.contentCharset
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respondText
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.readBuffer
import kotlinx.io.readByteArray
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private data class AppPrincipal(val key: String)

private const val AuthOptional = "auth-optional"
private const val AuthRequired = "auth-required"

// generous: the browser extension sends all the selected links of a page in one request, each one with its cookies
internal const val MAX_BODY_SIZE = 32L * 1024 * 1024

internal fun Application.setupRouting(
    json: Json,
    integrationHandler: IntegrationHandler,
    settings: IntegrationSettings,
) {
    refuseWebsites { origin -> isExtensionOrigin(origin, settings.extensionOrigins) }
    val apiKey = settings.apiKey
    install(Authentication) {
        apiKey(AuthOptional) {
            validate { receivedKey ->
                if (receivedKey == apiKey) {
                    AppPrincipal(receivedKey)
                } else null
            }
            skipWhen {
                !settings.apiKeyEnforced
            }
        }
        apiKey(AuthRequired) {
            validate { receivedKey ->
                if (receivedKey == apiKey) {
                    AppPrincipal(receivedKey)
                } else null
            }
        }
    }
    routing {
        authenticate(AuthOptional) {
            post("/add") {
                refuseInvalidRequest {
                    val newImportRequest = AddDownloadsFromIntegration.createFromRequest(
                        json = json,
                        jsonData = call.receiveLimitedText()
                    )
                    require(newImportRequest.items.isNotEmpty()) { "there is no item to download" }
                    integrationHandler.addDownloadByGui(newImportRequest)
                    call.respondText("OK")
                }
            }
            get("/queues") {
                val queues = integrationHandler.listQueues()
                val jsonResponse = json.encodeToString(ListSerializer(ApiQueueModel.serializer()), queues)
                call.respondText(jsonResponse, ContentType.Application.Json)
            }
            post("/ping") {
                call.respondText("pong")
            }
        }
        authenticate(AuthRequired) {
            post("/start-headless-download") {
                refuseInvalidRequest {
                    integrationHandler.addDownload(json.decodeFromString<NewDownloadTask>(call.receiveLimitedText()))
                    call.respondText("OK")
                }
            }
        }
    }
}

/**
 * A wrong request, like a typo in the JSON or a folder that can't be used, is not a failure of the app: the caller
 * learns what to correct. Anything else that goes wrong is still an error of the server.
 */
private suspend fun RoutingContext.refuseInvalidRequest(handleRequest: suspend () -> Unit) {
    try {
        handleRequest()
    } catch (e: IllegalArgumentException) {
        // the next lines repeat the received text
        val reason = e.message?.lineSequence()?.firstOrNull().orEmpty()
        call.respondText("Bad request: $reason", status = HttpStatusCode.BadRequest)
    }
}

/** The size is counted while reading, because the caller doesn't always announce it. */
private suspend fun ApplicationCall.receiveLimitedText(): String {
    val charset = try {
        request.contentCharset() ?: Charsets.UTF_8
    } catch (e: BadContentTypeFormatException) {
        throw BadRequestException("Illegal Content-Type header", e)
    }
    val body = receiveChannel().readBuffer(MAX_BODY_SIZE + 1).readByteArray()
    if (body.size > MAX_BODY_SIZE) throw PayloadTooLargeException(MAX_BODY_SIZE)
    return String(body, charset)
}
