package com.svdatcore.datload.android.pages.browser

import android.app.Application
import android.content.Intent
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PRIVATE_SCREEN =
    "component=com.svdatcore.datload/com.svdatcore.datload.android.pages.add.single.AddSingleDownloadActivity"

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class ExternalLinkTest {
    @Test
    fun `a page can not choose the screen that opens`() {
        val app = tap("intent://x#Intent;$PRIVATE_SCREEN;S.ComponentConfig=%7B%7D;end").app.shouldNotBeNull()

        app.component shouldBe null
        app.categories shouldContain Intent.CATEGORY_BROWSABLE
    }

    @Test
    fun `a page can not hide the screen in the selector of the link`() {
        val app = tap("intent://x#Intent;action=android.intent.action.MAIN;SEL;$PRIVATE_SCREEN;end").app.shouldNotBeNull()

        app.selector shouldBe null
        app.component shouldBe null
    }

    @Test
    fun `an ordinary link only reaches what is open to the web`() {
        val app = tap("mailto:someone@example.com").app.shouldNotBeNull()

        app.action shouldBe Intent.ACTION_VIEW
        app.dataString shouldBe "mailto:someone@example.com"
        app.categories shouldContain Intent.CATEGORY_BROWSABLE
    }

    @Test
    fun `no app opens without a tap`() {
        for (url in listOf("market://details?id=shop", "intent://x#Intent;scheme=shop;end")) {
            for (isForMainFrame in listOf(true, false)) {
                withClue("$url in the main frame: $isForMainFrame") {
                    externalLinkOf(url, isForMainFrame, hasGesture = false).app shouldBe null
                }
            }
        }
    }

    @Test
    fun `a tap in a frame opens the app but does not replace the page around it`() {
        val link = externalLinkOf(shopLink("https://shop.example/"), isForMainFrame = false, hasGesture = true)

        link.app.shouldNotBeNull()
        link.fallbackUrl shouldBe null
    }

    @Test
    fun `the page that comes back without a tap still gets its web address`() {
        val link = externalLinkOf(shopLink("https://shop.example/"), isForMainFrame = true, hasGesture = false)

        link.fallbackUrl shouldBe "https://shop.example/"
    }

    @Test
    fun `only a web address replaces the app`() {
        tap(shopLink("https://shop.example/")).fallbackUrl shouldBe "https://shop.example/"
        for (url in listOf("javascript:alert(1)", "file:///sdcard/a.html", "content://x/a", "data:text/html,a", "")) {
            withClue(url) { tap(shopLink(url)).fallbackUrl shouldBe null }
        }
    }

    @Test
    fun `the files of the phone and the scripts of the page are not given to another app`() {
        for (scheme in listOf("file", "content", "about", "javascript", "data", "blob")) {
            withClue(scheme) {
                tap("$scheme:x").app shouldBe null
                tap("intent://x#Intent;scheme=$scheme;package=com.android.chrome;end").app shouldBe null
            }
        }
    }

    @Test
    fun `a broken link does nothing`() {
        val link = tap("intent://x#Intent;i.count=many;S.browser_fallback_url=https%3A%2F%2Fshop.example%2F;end")

        link.app shouldBe null
        link.fallbackUrl shouldBe null
    }

    private fun tap(url: String) = externalLinkOf(url, isForMainFrame = true, hasGesture = true)

    private fun shopLink(fallbackUrl: String): String {
        return Intent(Intent.ACTION_VIEW)
            .setPackage("example.shop")
            .putExtra("browser_fallback_url", fallbackUrl)
            .toUri(Intent.URI_INTENT_SCHEME)
            .replaceFirst("intent:", "intent://x")
    }
}
