package com.svdatcore.datload.android.pages.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.svdatcore.datload.android.ComposeScreenTest
import com.svdatcore.datload.android.PHONE
import com.svdatcore.datload.android.PHONE_LANDSCAPE
import com.svdatcore.datload.android.TABLET
import com.svdatcore.datload.android.pages.home.sections.rail.homeRailWidth
import io.kotest.matchers.comparables.shouldBeGreaterThanOrEqualTo
import io.kotest.matchers.comparables.shouldBeLessThanOrEqualTo
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.robolectric.annotation.Config

private val bottomBarHeight = 60.dp

class HomeLayoutTest : ComposeScreenTest() {
    private var isDimmed by mutableStateOf(false)
    private var dimClicks = 0

    private fun showLayout(language: String = "en_US") = setScreen(language = language) {
        val slots = HomeSlots(
            rail = { contentPadding ->
                Box(Modifier.testTag("railArea").fillMaxHeight().padding(contentPadding).width(homeRailWidth)) {
                    Box(Modifier.testTag("rail").fillMaxSize())
                }
            },
            linkBar = { Box(Modifier.testTag("linkBar").fillMaxWidth().height(48.dp)) },
            downloads = { contentPadding ->
                Box(Modifier.fillMaxSize().padding(contentPadding)) {
                    Box(Modifier.testTag("downloads").fillMaxSize())
                }
            },
            bottomBar = { Box(Modifier.testTag("bottomBar").fillMaxWidth().height(bottomBarHeight)) },
            menus = { modifier -> Box(modifier) { Box(Modifier.testTag("menu").fillMaxWidth().height(100.dp)) } },
        )
        HomeLayout(slots, rememberLazyGridState(), isDimmed, onDimClick = { dimClicks++ })
    }

    private fun boundsOf(tag: String): DpRect = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()

    @Test
    fun `nothing covers the downloads on a phone`() = checkDownloadsAreClear()

    @Test
    @Config(qualifiers = TABLET)
    fun `nothing covers the downloads on a tablet`() = checkDownloadsAreClear()

    private fun checkDownloadsAreClear() {
        showLayout()

        val downloads = boundsOf("downloads")
        downloads.left shouldBeGreaterThanOrEqualTo boundsOf("rail").right
        downloads.top shouldBeGreaterThanOrEqualTo boundsOf("linkBar").bottom
        downloads.bottom shouldBeLessThanOrEqualTo boundsOf("bottomBar").top
        boundsOf("menu").bottom shouldBeLessThanOrEqualTo boundsOf("bottomBar").top
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `on a phone the bottom bar takes the whole width and the rail stops above it`() {
        showLayout()

        val bottomBar = boundsOf("bottomBar")
        bottomBar.left shouldBe 0.dp
        boundsOf("rail").bottom shouldBeLessThanOrEqualTo bottomBar.top
    }

    @Test
    @Config(qualifiers = PHONE_LANDSCAPE)
    fun `in landscape the bottom bar sits beside the rail, which keeps the whole height`() {
        showLayout()

        boundsOf("bottomBar").left shouldBe boundsOf("rail").right
        boundsOf("menu").left shouldBeGreaterThanOrEqualTo boundsOf("rail").right
        boundsOf("rail").bottom shouldBeGreaterThanOrEqualTo boundsOf("bottomBar").bottom
    }

    @Test
    fun `the rail moves to the right for right-to-left languages`() {
        showLayout(language = "ar_SA")

        boundsOf("downloads").right shouldBeLessThanOrEqualTo boundsOf("rail").left
    }

    @Test
    fun `a click outside an open menu closes it, even on the link bar`() {
        isDimmed = true
        showLayout()

        val linkBar = boundsOf("linkBar")
        compose.onRoot().performTouchInput {
            click(Offset(linkBar.left.toPx() + 10f, linkBar.top.toPx() + 10f))
        }

        dimClicks shouldBe 1
    }
}
