package com.svdatcore.datload.android.pages.browser

import android.webkit.CookieManager
import com.svdatcore.datload.android.ui.widget.WebViewState
import com.svdatcore.datload.shared.pages.adddownload.AddDownloadCredentialsInUiProps
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import com.svdatcore.core.util.HttpUrlUtils
import com.svdatcore.core.util.torrent.TorrentLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

typealias DatloadWebRequestId = String

data class DatloadWebRequest(
    val url: String,
    val headers: Map<String, String>,
    val page: String?,
) {
    val id: DatloadWebRequestId = url
}

interface RequestInterceptor {
    fun interceptRequest(request: DatloadWebRequest)
}

class DownloadInterceptor(
    private val scope: CoroutineScope,
    private val recognize: (AddDownloadCredentialsInUiProps) -> AddDownloadCredentialsInUiProps = { it },
    private val onNewDownload: (newDownloads: List<AddDownloadCredentialsInUiProps>) -> Unit,
) : RequestInterceptor {
    private val requests = mutableMapOf<String, DatloadWebRequest>()

    fun onDownloadStart(
        url: String?,
        userAgent: String?,
        page: String?,
        tab: DatloadBrowserTab,
    ) {
        if (url == null) {
            return
        }
        if (!HttpUrlUtils.isValidUrl(url) && TorrentLink.parse(url) !is TorrentLink.Magnet) {
            return
        }
        val webRequest = getWebRequestOrDefault(
            url = url,
            userAgent = userAgent,
            page = page,
            webViewState = tab.tabState,
        )
        onNewDownload(
            listOf(
                recognize(
                    AddDownloadCredentialsInUiProps(
                        HttpDownloadCredentials(
                            link = webRequest.url,
                            headers = webRequest.headers,
                            downloadPage = webRequest.page,
                        ),
                        AddDownloadCredentialsInUiProps.Configs()
                    )
                )
            )
        )
    }

    override fun interceptRequest(
        request: DatloadWebRequest,
    ) {
        addToHeaders(request)
    }

    private fun addToHeaders(request: DatloadWebRequest) {
        requests[request.id] = request
        scope.launch {
            delay(REMOVE_REQUESTS_DELAY.milliseconds)
            requests.remove(request.id)
        }
    }

    private fun getWebRequestOrDefault(
        url: String,
        userAgent: String?,
        page: String?,
        webViewState: WebViewState,
    ): DatloadWebRequest {
        var request = requests[url]
        if (request == null) {
            request = DatloadWebRequest(
                url = url,
                headers = emptyMap(),
                page = getPageUrl(webViewState) ?: page,
            )
        }
        return request
            .withUserAgent(userAgent)
            .withCookieManagerCookies()
    }

    private fun DatloadWebRequest.withUserAgent(userAgent: String?): DatloadWebRequest {
        val request = this
        if (userAgent == null) {
            return request
        }
        val userAgentKey = "User-Agent"
        if (request.headers.containsKey(userAgentKey)) {
            return request
        }
        return request.copy(
            headers = request.headers.plus(
                userAgentKey to userAgent
            )
        )
    }

    private fun DatloadWebRequest.withCookieManagerCookies(): DatloadWebRequest {
        val request = this
        val cookieFromCookieManager =
            CookieManager.getInstance().getCookie(url)?.takeIf { it.isNotBlank() } ?: return request
        val cookieKey = "Cookie"
        val currentCookie = request.headers[cookieKey]?.takeIf { it.isNotBlank() }
        return request.copy(
            headers = request.headers.plus(
                cookieKey to if (currentCookie != null) {
                    "$currentCookie; $cookieFromCookieManager"
                } else {
                    cookieFromCookieManager
                }
            )
        )
    }

    private fun getPageUrl(state: WebViewState): String? {
        return state.lastLoadedUrl
    }

    companion object {
        private const val REMOVE_REQUESTS_DELAY = 20_000L
    }
}
