package com.svdatcore.datload.android.pages.browser

import android.content.Context
import android.content.Intent
import android.os.Message
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.android.pages.add.AddDownloadActivity
import com.svdatcore.datload.android.ui.widget.AccompanistWebChromeClient
import com.svdatcore.datload.android.ui.widget.AccompanistWebViewClient
import com.svdatcore.datload.android.ui.widget.WebContent
import com.svdatcore.datload.android.ui.widget.WebViewNavigator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

class WebViewRegistry(
    private val scope: CoroutineScope,
    private val browserComponent: BrowserComponent,
) : WebViewFactory {
    val viewHolders = mutableMapOf<DatloadBrowserTabId, WebViewHolder>()
    fun onTabsUpdated(
        webViewStates: DatloadTabs,
    ) {
        val webViewStateIds = webViewStates.tabs.map { it.tabId }.toSet()
        for (viewHolderKey in viewHolders.keys.toList()) {
            if (viewHolderKey !in webViewStateIds) {
                removeViewHolder(viewHolderKey)
            }
        }
    }

    fun getWebViewHolder(
        tab: DatloadBrowserTab
    ): WebViewHolder {
        return viewHolders.getOrPut(tab.tabId, {
            WebViewHolder(
                tab = tab,
                navigator = WebViewNavigator(scope),
                webView = null,
                client = DatloadWebViewClient(browserComponent.downloadInterceptor, scope) { wasOnScreen ->
                    browserComponent.onRendererGone(tab.tabId, wasOnScreen)
                },
                chromeClient = DatloadChromeClient(browserComponent, ::getWebViewHolder),
                webViewFactory = this,
            )
        })
    }

    fun removeViewHolder(id: String) {
        viewHolders.remove(id)?.release()
    }

    fun disposeAll() {
        viewHolders.forEach { (_, holder) ->
            holder.release()
        }
        viewHolders.clear()
    }

    override fun createWebView(
        context: Context,
        tab: DatloadBrowserTab,
    ): DatloadWebView {
        return DatloadWebView(context).apply {
            val webView = this
            webView.settings.javaScriptEnabled = true
            webView.settings.domStorageEnabled = true
            webView.settings.allowFileAccess = false
            webView.settings.allowContentAccess = false
            webView.settings.setSupportZoom(true)
            webView.settings.builtInZoomControls = false
            webView.settings.setSupportMultipleWindows(true)
            webView.settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            webView.isLongClickable = true
            webView.setOnLongClickListener {
                val hit = webView.hitTestResult

                if (hit.type == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                    hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                ) {
                    val url = hit.extra ?: return@setOnLongClickListener false

                    browserComponent.onLinkSelected(
                        url,
                        tab,
                    )
                    true
                } else {
                    false
                }
            }
            webView.setDownloadListener { url, userAgent, _, _, _ ->
                scope.launch(Dispatchers.Main) {
                    if (!webView.canGoBack() && webView.originalUrl == null) {
                        browserComponent.closeTab(tab.tabId)
                    }
                    browserComponent.downloadInterceptor.onDownloadStart(
                        url,
                        userAgent,
                        webView.originalUrl ?: webView.openedBy,
                        tab,
                    )
                }
            }
            webView.tabId = tab.tabId
        }
    }

}

data class WebViewHolder(
    val tab: DatloadBrowserTab,
    var webView: DatloadWebView? = null,
    val navigator: WebViewNavigator,
    val client: DatloadWebViewClient,
    val chromeClient: DatloadChromeClient,
    private val webViewFactory: WebViewFactory,
) {

    fun activate(context: Context): DatloadWebView {
        return if (webView != null) {
            (webView!!).also {
                it.onResume()
            }
        } else {
            webViewFactory.createWebView(context, tab).also { webView = it }
        }
    }

    fun deactivate() {
        webView?.onPause()
        // prevent reloading after activated again
        tab.tabState.content = WebContent.NavigatorOnly
    }

    fun release() {
        webView?.onPause()
        webView?.destroy()
        webView = null
    }
}

interface WebViewFactory {
    fun createWebView(
        context: Context,
        tab: DatloadBrowserTab,
    ): DatloadWebView
}

class DatloadWebViewClient(
    private val requestInterceptor: DownloadInterceptor,
    private val scope: CoroutineScope,
    private val onRendererGone: (wasOnScreen: Boolean) -> Unit,
) : AccompanistWebViewClient() {
    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
        if (request != null) {
            scope.launch(Dispatchers.Main) {
                requestInterceptor.interceptRequest(
                    DatloadWebRequest(
                        url = request.url.toString(),
                        headers = request.requestHeaders,
                        page = view?.originalUrl ?: view?.url
                    )
                )
            }
        }
        return super.shouldInterceptRequest(view, request)
    }

    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest
    ): Boolean {

        val url = request.url.toString()

        // Let WebView load normal web pages
        if (url.startsWith("http://") || url.startsWith("https://")) {
            return false
        }

        // The other torrent apps are not asked: the user is already in an app that downloads them
        if (TorrentLink.parse(url) is TorrentLink.Magnet) {
            view.context.startActivity(AddDownloadActivity.createIntent(view.context, request.url))
            return true
        }

        // Handle intent:// URIs and ALL other schemes (deep links)
        val externalLink = externalLinkOf(url, request.isForMainFrame, request.hasGesture())
        val isAppOpened = externalLink.app?.let { openApp(view.context, it) } ?: false
        if (!isAppOpened) {
            externalLink.fallbackUrl?.let { view.loadUrl(it) }
        }
        return true
    }

    // the system hides most of the installed apps from us: the only way to know is to try
    private fun openApp(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        onRendererGone(view.windowVisibility == View.VISIBLE)
        // otherwise the system closes the app, with its downloads
        return true
    }
}

class DatloadChromeClient(
    private val browserComponent: BrowserComponent,
    private val createWebViewHolder: (tab: DatloadBrowserTab) -> WebViewHolder,
) : AccompanistWebChromeClient() {
    override fun onCreateWindow(
        view: WebView?,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message?
    ): Boolean {
        if (view == null) return false
        val transport = (resultMsg?.obj as? WebView.WebViewTransport) ?: return false
        val newTab = browserComponent.newTab(
            id = UUID.randomUUID().toString(),
            switch = true,
            url = null,
            openedBy = (view as? DatloadWebView)?.tabId
        )
        val newWebView = createWebViewHolder(newTab).activate(view.context)
        newWebView.openedBy = view.originalUrl ?: view.url
        transport.webView = newWebView
        resultMsg.sendToTarget()
        return true
    }
}

class DatloadWebView(
    context: Context,
) : WebView(context) {
    var openedBy: String? = null
    var tabId: String? = null
}
