package com.svdatcore.core.downloader.connection

import com.svdatcore.core.downloader.connection.proxy.*
import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import com.svdatcore.core.downloader.downloaditem.http.IHttpBasedDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.http.IHttpDownloadCredentials
import com.svdatcore.core.downloader.utils.await
import okhttp3.*
import java.util.concurrent.TimeUnit

class OkHttpHttpDownloaderClient(
    okHttpClient: OkHttpClient,
    private val customUserAgentProvider: UserAgentProvider,
    private val proxyStrategyProvider: ProxyStrategyProvider,
    systemProxySelectorProvider: SystemProxySelectorProvider,
    autoConfigurableProxyProvider: AutoConfigurableProxyProvider,
) : HttpDownloaderClient() {
    private val clients = ProxiedHttpClients(
        directClient = okHttpClient.newBuilder()
            .addNetworkInterceptor(CrossSiteCookieInterceptor)
            .connectionPool(ConnectionPool(MAX_IDLE_CONNECTIONS, KEEP_ALIVE_MINUTES, TimeUnit.MINUTES))
            .build(),
        systemProxySelectorProvider = systemProxySelectorProvider,
        autoConfigurableProxyProvider = autoConfigurableProxyProvider,
    )

    private fun newCall(
        downloadCredentials: IHttpBasedDownloadCredentials,
        start: Long?,
        end: Long?,
        extraBuilder: Request.Builder.() -> Unit,
    ): Call {
        val rangeHeader = start?.let {
            createRangeHeader(start, end)
        }
        return clients
            .getClient(proxyStrategyProvider.getProxyStrategyFor(downloadCredentials.link))
            .newCall(
                Request.Builder()
                    .url(downloadCredentials.link)
                    .apply {
                        defaultHeadersInFirst().forEach { (k, v) ->
                            header(k, v)
                        }
                        // we don't to add something that we sure that it will be overridden later
                        if (downloadCredentials.userAgent == null) {
                            // only add default user agent if we don't specify it
                            val customUserAgent = customUserAgentProvider.getUserAgent()
                                ?: getDefaultUserAgent()
                            header("User-Agent", customUserAgent)
                        }
                        downloadCredentials.headers
                            ?.filter {
                                //OkHttp handles this header and if we override it,
                                //makes redirected links to have this "Host" instead of their own!, and cause error
                                !it.key.equals("Host", true)
                            }
                            ?.forEach { (k, v) ->
                                header(k, v)
                            }
                        defaultHeadersInLast().forEach { (k, v) ->
                            header(k, v)
                        }
                        val username = downloadCredentials.username
                        val password = downloadCredentials.password
                        // some servers take a token as the user name, without any password
                        if (username?.isNotBlank() == true) {
                            header("Authorization", Credentials.basic(username, password.orEmpty()))
                        }
                        downloadCredentials.userAgent?.let { userAgent ->
                            header("User-Agent", userAgent)
                        }
                    }
                    .apply(extraBuilder)
                    .apply {
                        if (rangeHeader != null) {
                            header(rangeHeader.first, rangeHeader.second)
                        }
                    }
                    .build()
            )
    }

    override suspend fun actualHead(
        credentials: IHttpDownloadCredentials,
        start: Long?,
        end: Long?,
    ): HttpResponseInfo {
        val call = newCall(
            downloadCredentials = credentials,
            start = start,
            end = end,
            extraBuilder = {
//                head()
            }
        )
        call.await().use { response ->
//            println(response.headers)
            if (response.body.contentLength() !in 0..MAX_IGNORED_BODY_SIZE) {
                // the server sends the whole file: without this, it would be received for nothing during the closing
                call.cancel()
            }
            return createFileInfo(response)
        }
    }

    private fun createFileInfo(response: Response): HttpResponseInfo {
        return HttpResponseInfo(
            statusCode = response.code,
            message = response.message,
            requestUrl = response.request.url.toString(),
            requestHeaders = response.request.headers.associate { (key, value) ->
                key.lowercase() to value
            },
            responseHeaders = response.headers.associate { (key, value) ->
                key.lowercase() to value
            },
        )
    }

    override suspend fun actualConnect(
        credentials: IHttpBasedDownloadCredentials,
        start: Long?,
        end: Long?,
    ): Connection<HttpResponseInfo> {
        val call = newCall(
            downloadCredentials = credentials,
            start = start,
            end = end,
            extraBuilder = {
                get()
            }
        )
        val response = call.await()
        val body = runCatching {
            requireNotNull(response.body) {
                "body is null"
            }
        }.onFailure {
            response.close()
        }.getOrThrow()
        return Connection(
            source = body.source(),
            contentLength = body.contentLength(),
            responseInfo = createFileInfo(response),
            abort = call::cancel,
        )
    }

    private companion object {
        // a download can use many connections, the next one of the same site starts faster with them
        const val MAX_IDLE_CONNECTIONS = 32
        const val KEEP_ALIVE_MINUTES = 1L

        // a short answer is worth reading to its end, because its connection can be used again
        const val MAX_IGNORED_BODY_SIZE = 16 * 1024L
    }
}
