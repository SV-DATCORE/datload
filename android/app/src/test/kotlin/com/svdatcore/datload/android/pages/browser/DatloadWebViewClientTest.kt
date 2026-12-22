package com.svdatcore.datload.android.pages.browser

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class DatloadWebViewClientTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).create().get()
    private val webView = WebView(activity)
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val client = DatloadWebViewClient(
        requestInterceptor = DownloadInterceptor(scope, onNewDownload = {}),
        scope = scope,
        onRendererGone = {},
    )

    @Test
    fun `an app opens even when the system does not say that it is installed`() {
        tap("mailto:someone@example.com") shouldBe true

        val started = shadowOf(activity).nextStartedActivity
        started.action shouldBe Intent.ACTION_VIEW
        started.dataString shouldBe "mailto:someone@example.com"
    }

    @Test
    fun `the page given by the link replaces the app that is not installed`() {
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true)

        tap("intent://x#Intent;scheme=shop;S.browser_fallback_url=https%3A%2F%2Fshop.example%2F;end") shouldBe true

        shadowOf(activity).nextStartedActivity shouldBe null
        shadowOf(webView).lastLoadedUrl shouldBe "https://shop.example/"
    }

    @Test
    fun `the tab stays on its page when the app opens`() {
        tap("intent://x#Intent;scheme=shop;S.browser_fallback_url=https%3A%2F%2Fshop.example%2F;end") shouldBe true

        shadowOf(activity).nextStartedActivity shouldNotBe null
        shadowOf(webView).lastLoadedUrl shouldBe null
    }

    @Test
    fun `a page can not open a private screen of Datload`() {
        tap("intent://x#Intent;component=com.svdatcore.datload/.pages.add.single.AddSingleDownloadActivity;end")

        shadowOf(activity).nextStartedActivity.component shouldBe null
    }

    @Test
    fun `web pages stay in the tab`() {
        tap("https://example.com/") shouldBe false
        tap("http://example.com/") shouldBe false
    }

    private fun tap(url: String): Boolean = client.shouldOverrideUrlLoading(webView, Tap(url))

    private class Tap(private val url: String) : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)
        override fun isForMainFrame() = true
        override fun isRedirect() = false
        override fun hasGesture() = true
        override fun getMethod() = "GET"
        override fun getRequestHeaders() = emptyMap<String, String>()
    }
}
