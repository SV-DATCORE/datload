package com.svdatcore.core.downloader.connection.ftp

import com.svdatcore.core.downloader.connection.Connection
import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategyProvider
import com.svdatcore.core.downloader.connection.proxy.SystemProxySelectorProvider
import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import com.svdatcore.core.downloader.downloaditem.http.IHttpBasedDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.http.IHttpDownloadCredentials
import com.svdatcore.core.util.FtpLink
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Dns
import okio.Buffer
import org.apache.commons.net.ftp.FTPConnectionClosedException
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resumeWithException

/**
 * Downloads the `ftp` links.
 *
 * Its answers look like the ones of an HTTP server: this way, the parts, the resuming and the speed limits work the
 * same for both.
 */
class FtpDownloaderClient(
    private val dns: Dns,
    proxyStrategyProvider: ProxyStrategyProvider,
    systemProxySelectorProvider: SystemProxySelectorProvider,
    autoConfigurableProxyProvider: AutoConfigurableProxyProvider,
) : HttpDownloaderClient() {
    private val routes = FtpRoutes(proxyStrategyProvider, systemProxySelectorProvider, autoConfigurableProxyProvider)

    override suspend fun actualHead(
        credentials: IHttpDownloadCredentials,
        start: Long?,
        end: Long?,
    ): HttpResponseInfo {
        val request = FtpRequest.of(credentials, start, end)
        return usingSession(request, onRefusal = request::toResponse) { session ->
            val file = session.readInfo()
            request.toResponse(file, range = findRange(session, request, file)).also { session.abort() }
        }
    }

    override suspend fun actualConnect(
        credentials: IHttpBasedDownloadCredentials,
        start: Long?,
        end: Long?,
    ): Connection<HttpResponseInfo> {
        val request = FtpRequest.of(credentials, start, end)
        return usingSession(
            request = request,
            onRefusal = { Connection(source = Buffer(), contentLength = 0, responseInfo = request.toResponse(it)) },
        ) { session ->
            val file = session.readInfo()
            val range = findRange(session, request, file)
            val length = range?.let { it.last - it.first + 1 } ?: file.size
            Connection(
                source = FtpFileSource(session.receive(offset = range?.first ?: 0), session, limit = length),
                contentLength = length ?: -1,
                responseInfo = request.toResponse(file, range),
                abort = session::abort,
            )
        }
    }

    /** @return null when the server can only give the whole file */
    private fun findRange(session: FtpSession, request: FtpRequest, file: FtpFileInfo): LongRange? {
        val start = request.start ?: return null
        val last = (file.size ?: return null) - 1
        if (start !in 0..last || !session.canRestart()) return null
        return start..(request.end?.coerceIn(start, last) ?: last)
    }

    /** Tries each address of the server until one answers. */
    private suspend fun <T> usingSession(
        request: FtpRequest,
        onRefusal: (FtpRefusal) -> T,
        block: (FtpSession) -> T,
    ): T {
        var lastFailure: IOException? = null
        for (route in routes.find(request.link)) {
            val addresses = try {
                findAddresses(request.link, route)
            } catch (e: IOException) {
                lastFailure = e
                continue
            }
            for (address in addresses) {
                val session = FtpSession(request.link, route)
                try {
                    return closingWhenCancelled(session) {
                        session.open(address, request.account)
                        block(session)
                    }
                } catch (e: FtpRefusal) {
                    // it is an answer, the same server would give it again
                    return onRefusal(e)
                } catch (e: FTPConnectionClosedException) {
                    return onRefusal(session.toRefusal(e))
                } catch (e: IOException) {
                    lastFailure = e
                }
            }
        }
        throw lastFailure ?: IOException("the FTP server has no address")
    }

    private fun findAddresses(link: FtpLink, route: FtpRoute): List<InetAddress> = when {
        // only its name is used: this computer may not be able to find the servers behind the proxy
        route.proxy.type() != Proxy.Type.DIRECT ->
            listOf(InetAddress.getByAddress(link.host, ByteArray(IPV4_SIZE)))

        link.isIpAddress -> listOf(InetAddress.getByName(link.host))
        else -> dns.lookup(link.host)
    }

    /** The network calls of [block] don't see a cancellation, but closing their sockets stops them. */
    private suspend fun <T> closingWhenCancelled(session: FtpSession, block: () -> T): T =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { session.abort() }
            runCatching(block)
                .onSuccess { result -> continuation.resume(result) { _, _, _ -> session.abort() } }
                .onFailure { failure ->
                    session.abort()
                    continuation.resumeWithException(failure)
                }
        }

    private companion object {
        const val IPV4_SIZE = 4
    }
}

private class FtpRequest(val link: FtpLink, val account: FtpAccount, val start: Long?, val end: Long?) {
    fun toResponse(file: FtpFileInfo, range: LongRange?): HttpResponseInfo {
        val length = range?.let { it.last - it.first + 1 } ?: file.size
        return HttpResponseInfo(
            statusCode = if (range != null) PARTIAL_CONTENT else OK,
            message = "OK",
            requestUrl = link.publicAddress,
            responseHeaders = buildMap {
                length?.let { put("content-length", it.toString()) }
                range?.let { put("content-range", "bytes ${it.first}-${it.last}/${file.size}") }
                file.lastModified?.let { put("last-modified", formatDate(it)) }
            },
        )
    }

    fun toResponse(refusal: FtpRefusal) = HttpResponseInfo(
        statusCode = refusal.httpStatus,
        message = refusal.replyText,
        requestUrl = link.publicAddress,
        responseHeaders = if (refusal.httpStatus == UNAUTHORIZED) mapOf("www-authenticate" to "Basic") else emptyMap(),
    )

    companion object {
        private const val OK = 200
        private const val PARTIAL_CONTENT = 206
        private const val UNAUTHORIZED = 401
        private val httpDate = DateTimeFormatter
            .ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US)
            .withZone(ZoneOffset.UTC)

        private fun formatDate(date: Instant): String = httpDate.format(date)

        fun of(credentials: IHttpBasedDownloadCredentials, start: Long?, end: Long?): FtpRequest {
            val link = requireNotNull(FtpLink.parse(credentials.link)) { "this is not the link of a file" }
            return FtpRequest(link, findAccount(credentials, link), start, end)
        }

        private fun findAccount(credentials: IHttpBasedDownloadCredentials, link: FtpLink): FtpAccount {
            val username = credentials.username?.takeIf(String::isNotBlank)
            val account = when {
                username != null -> FtpAccount(username, credentials.password.orEmpty())
                link.username != null -> FtpAccount(link.username.orEmpty(), link.password.orEmpty())
                else -> FtpAccount.Anonymous
            }
            require(listOf(account.username, account.password).none { it.any(Char::isISOControl) }) {
                "the name and the password must stay on one line"
            }
            return account
        }
    }
}
