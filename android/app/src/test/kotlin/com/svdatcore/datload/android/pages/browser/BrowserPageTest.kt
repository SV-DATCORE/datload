package com.svdatcore.datload.android.pages.browser

import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import androidx.datastore.core.DataStore
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.svdatcore.datload.android.ComposeScreenTest
import com.svdatcore.datload.android.storage.BrowserBookmark
import com.svdatcore.datload.android.storage.BrowserBookmarksStorage
import com.svdatcore.datload.shared.torrent.download.TorrentDownloader
import com.svdatcore.datload.shared.torrent.engine.TorrentEngine
import com.svdatcore.datload.shared.torrent.engine.TorrentTransfer
import com.svdatcore.datload.shared.torrent.metadata.TorrentFileClient
import com.svdatcore.datload.shared.torrent.metadata.TorrentSource
import com.svdatcore.datload.shared.torrent.ui.TorrentDownloaderInUi
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldNotBeSameInstanceAs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

private const val PAGE = "https://example.com/heavy"

class BrowserPageTest : ComposeScreenTest() {
    private val scope = CoroutineScope(SupervisorJob())
    private lateinit var browser: BrowserComponent

    @Before
    fun openTheBrowser() {
        // the storage of the bookmarks asks for it
        startKoin { modules(module { single { scope } }) }
        browser = BrowserComponent(
            componentContext = DefaultComponentContext(LifecycleRegistry()),
            context = RuntimeEnvironment.getApplication(),
            json = Json,
            browserBookmarksStorage = BrowserBookmarksStorage(NoBookmarks),
            torrents = noTorrents(),
        )
        setScreen { BrowserPage(browser) }
    }

    @After
    fun closeTheBrowser() {
        scope.cancel()
        stopKoin()
    }

    @Test
    fun `the pages have no access to the files of the phone`() {
        val settings = openPage().settings

        settings.allowFileAccess shouldBe false
        settings.allowContentAccess shouldBe false
    }

    @Test
    fun `a page whose renderer died is loaded again in a new view`() {
        val dead = openPage()

        dead.loseRenderer() shouldBe true

        val alive = shownWebViews().single()
        alive shouldNotBeSameInstanceAs dead
        shadowOf(alive).lastLoadedUrl shouldBe PAGE
        shadowOf(dead).wasDestroyCalled() shouldBe true
    }

    @Test
    fun `a page that kills its renderer again is closed`() {
        openPage().loseRenderer()
        val second = shownWebViews().single()

        second.loseRenderer() shouldBe true

        browser.tabs.value.tabs.shouldBeEmpty()
        shownWebViews().shouldBeEmpty()
        shadowOf(second).wasDestroyCalled() shouldBe true
    }

    @Test
    fun `a tab that was not on the screen stays, whatever happens to the others`() {
        val hidden = openPage()
        val other = browser.newTab("https://example.com/other")
        compose.waitForIdle()

        hidden.loseRenderer() shouldBe true
        browser.onRendererGone(browser.tabs.value.tabs.first().tabId, wasOnScreen = false)
        compose.waitForIdle()

        shadowOf(hidden).wasDestroyCalled() shouldBe true
        browser.tabs.value.activeTab shouldBe other
        browser.tabs.value.tabs.first().tabState.lastLoadedUrl shouldBe PAGE
        browser.switchTab(browser.tabs.value.tabs.first().tabId)
        compose.waitForIdle()
        shadowOf(shownWebViews().single()).lastLoadedUrl shouldBe PAGE
    }

    private fun openPage(): WebView {
        browser.newTab(PAGE)
        compose.waitForIdle()
        return shownWebViews().single().also {
            // the web view of the tests does not load anything
            shadowOf(it).webViewClient.onPageStarted(it, PAGE, null)
        }
    }

    /** The system tells it to every web view, they all share the same renderer. */
    private fun WebView.loseRenderer(): Boolean {
        val isHandled = shadowOf(this).webViewClient.onRenderProcessGone(this, KilledBySystem)
        compose.waitForIdle()
        return isHandled
    }

    private fun shownWebViews(): List<WebView> = webViewsIn(compose.activity.window.decorView)

    private fun webViewsIn(view: View): List<WebView> = when (view) {
        is WebView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { webViewsIn(view.getChildAt(it)) }
        else -> emptyList()
    }

    private object KilledBySystem : RenderProcessGoneDetail() {
        override fun didCrash() = false
        override fun rendererPriorityAtExit() = WebView.RENDERER_PRIORITY_IMPORTANT
    }

    private object NoBookmarks : DataStore<List<BrowserBookmark>> {
        override val data = flowOf(emptyList<BrowserBookmark>())
        override suspend fun updateData(transform: suspend (List<BrowserBookmark>) -> List<BrowserBookmark>) =
            transform(emptyList())
    }

    private fun noTorrents(): TorrentDownloaderInUi {
        val engine = object : TorrentEngine {
            override suspend fun read(content: ByteArray) = error("not used")
            override suspend fun fetch(magnet: String) = error("not used")
            override fun download(transfer: TorrentTransfer) = error("not used")
        }
        val source = TorrentSource(engine, TorrentFileClient(lazy { error("not used") }))
        val units = object : SizeAndSpeedUnitProvider {
            override val sizeUnit get() = error("not used")
            override val speedUnit get() = error("not used")
        }
        return TorrentDownloaderInUi(TorrentDownloader(engine, source), source, units, savedMetadata = { null })
    }
}
