package com.svdatcore.datload.android.pages.home.sections.rail

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.svdatcore.core.downloader.db.QueueModel
import com.svdatcore.datload.android.ComposeScreenTest
import com.svdatcore.datload.android.PHONE_LANDSCAPE
import com.svdatcore.datload.android.pages.home.testCategories
import com.svdatcore.datload.shared.pages.home.category.DefinedStatusCategories
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.Test
import org.robolectric.annotation.Config

private val mainQueue = QueueModel(id = 0, name = "Main")
private val nightQueue = QueueModel(id = 1, name = "Night")

class HomeRailTest : ComposeScreenTest() {
    private val events = mutableListOf<String>()
    private val categories = testCategories.getDefaultCategories()

    private fun showRail(
        selected: RailEntry = RailEntry.Status(DefinedStatusCategories.All),
        queues: List<QueueModel> = listOf(mainQueue),
    ) = setScreen {
        HomeRail(
            state = HomeRailState(selected, categories, queues, openedCategoryMenu = null),
            actions = HomeRailActions(
                onStatusClick = { events += "status ${DefinedStatusCategories.values().indexOf(it)}" },
                onCategoryClick = { events += "category ${it.name}" },
                onOpenCategoryMenu = { events += "menu ${it.name}" },
                onCloseCategoryMenu = { events += "close menu" },
                onQueueClick = { events += "queue ${it.name}" },
                onSettingsClick = { events += "settings" },
            ),
            contentPadding = PaddingValues.Zero,
        )
    }

    private fun entry(label: String) = compose.onNodeWithContentDescription(label)

    @Test
    fun `each entry does what its name says`() {
        showRail()

        entry("Finished").performClick()
        entry("Videos").performScrollTo().performClick()
        entry("Settings").performClick()

        events shouldContainExactly listOf("status 1", "category Videos", "settings")
    }

    @Test
    fun `only the current entry is marked as selected`() {
        val videos = categories.first { it.name == "Videos" }
        showRail(selected = RailEntry.FileCategory(videos.id))

        entry("Videos").assertIsSelected()
        entry("All").assertIsNotSelected()
        entry("Queues").assertIsNotSelected()
    }

    @Test
    fun `a long press on a category asks for its options`() {
        showRail()

        entry("Videos").performScrollTo().performTouchInput { longClick() }

        events shouldContainExactly listOf("menu Videos")
    }

    @Test
    fun `the only queue opens at once`() {
        showRail()

        entry("Queues").performScrollTo().performClick()

        events shouldContainExactly listOf("queue Main")
    }

    @Test
    fun `with several queues a menu asks which one`() {
        showRail(queues = listOf(mainQueue, nightQueue))

        entry("Queues").performScrollTo().performClick()
        compose.onNodeWithText("Night").performClick()

        events shouldContainExactly listOf("queue Night")
    }

    @Test
    fun `entries are large enough for a finger`() {
        showRail()

        entry("All").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        entry("Settings").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    @Config(qualifiers = PHONE_LANDSCAPE)
    fun `on a short screen the settings stay visible and the rest scrolls`() {
        showRail()

        entry("Settings").assertIsDisplayed()
        entry("Queues").performScrollTo().assertIsDisplayed()
    }
}
