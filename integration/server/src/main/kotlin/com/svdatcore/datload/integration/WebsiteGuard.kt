package com.svdatcore.datload.integration

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.response.respondText

private val NamesOfThisComputer = Regex("""(localhost|127\.0\.0\.1|\[::1])(:\d+)?""", RegexOption.IGNORE_CASE)

// Firefox gives a different address to the same extension on every computer, so it cannot be listed
private const val FIREFOX_EXTENSIONS = "moz-extension://"

/**
 * Every website can send requests to the servers of this computer, and the browser of the user delivers them.
 * Browsers write who is asking in `Origin` and pages cannot change it: only [isTrustedOrigin] callers may go on.
 * Programs and scripts do not send this header.
 *
 * `Host` is checked too: a website can point its own name to this computer, then nothing looks foreign any more.
 *
 * Install it before the routes.
 */
fun Application.refuseWebsites(isTrustedOrigin: (origin: String) -> Boolean) {
    intercept(ApplicationCallPipeline.Plugins) {
        val headers = call.request.headers
        val isForThisComputer = headers[HttpHeaders.Host]?.let(NamesOfThisComputer::matches) == true
        val isCallerTrusted = headers.getAll(HttpHeaders.Origin).orEmpty().all(isTrustedOrigin)
        if (!isForThisComputer || !isCallerTrusted) {
            call.respondText("Forbidden", status = HttpStatusCode.Forbidden)
            finish()
        }
    }
}

/** @param extensionOrigins accepted with or without the final slash that native messaging manifests need */
internal fun isExtensionOrigin(origin: String, extensionOrigins: List<String>): Boolean =
    origin.startsWith(FIREFOX_EXTENSIONS) || extensionOrigins.any { it.removeSuffix("/") == origin }
