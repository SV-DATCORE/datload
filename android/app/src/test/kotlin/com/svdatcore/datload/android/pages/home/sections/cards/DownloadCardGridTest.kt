package com.svdatcore.datload.android.pages.home.sections.cards

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.monitor.IDownloadItemState
import com.svdatcore.datload.android.ComposeScreenTest
import com.svdatcore.datload.android.pages.home.FakeFileIconProvider
import com.svdatcore.datload.android.pages.home.GIBIBYTE
import com.svdatcore.datload.android.pages.home.MEBIBYTE
import com.svdatcore.datload.android.pages.home.brokenByNetwork
import com.svdatcore.datload.android.pages.home.finishedDownload
import com.svdatcore.datload.android.pages.home.pausedByUser
import com.svdatcore.datload.android.pages.home.unfinishedDownload
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.robolectric.annotation.Config

class DownloadCardGridTest : ComposeScreenTest() {
    private val running = unfinishedDownload(
        status = DownloadJobStatus.Downloading,
        id = 1,
        name = "running.mkv",
        size = 100 * MEBIBYTE,
        downloaded = 62 * MEBIBYTE,
        speed = MEBIBYTE,
    )
    private val finished = finishedDownload(id = 2, name = "finished.mp3")

    private var selectedIds by mutableStateOf(emptyList<Long>())
    private val opened = mutableListOf<Long>()

    private fun showCards(
        vararg downloads: IDownloadItemState,
        errorReasons: Map<Long, DownloadErrorReason> = emptyMap(),
        isFiltered: Boolean = false,
    ) = setScreen {
        DownloadCardGrid(
            downloads = downloads.toList(),
            selectedIds = selectedIds,
            errorReasons = errorReasons,
            isFiltered = isFiltered,
            onClick = { opened += it.id },
            onSelectionChange = { id, isSelected ->
                selectedIds = if (isSelected) selectedIds + id else selectedIds - id
            },
            onClearSelection = { selectedIds = emptyList() },
            fileIconProvider = FakeFileIconProvider,
            gridState = rememberLazyGridState(),
            contentPadding = PaddingValues.Zero,
        )
    }

    private fun card(name: String) = compose.onNodeWithText(name)

    @Test
    fun `a running download shows its size, speed, time left and progress`() {
        showCards(running)

        card("running.mkv")
            .assert(hasText("100 MiB", substring = true))
            .assert(hasText("1 MiB/s", substring = true))
            .assert(hasText("38 sec", substring = true))
            .assert(hasText("62%"))
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(0.62f, 0f..1f)), useUnmergedTree = true)
            .assertExists()
    }

    @Test
    fun `the time left is rounded to what matters`() {
        val size = 4 * GIBIBYTE
        showCards(
            unfinishedDownload(
                DownloadJobStatus.Downloading, id = 3, name = "minutes.iso",
                size = size, downloaded = size - 1044 * MEBIBYTE, speed = MEBIBYTE,
            ),
            unfinishedDownload(
                DownloadJobStatus.Downloading, id = 4, name = "hours.iso",
                size = 10 * GIBIBYTE, downloaded = 10 * GIBIBYTE - 7530 * MEBIBYTE, speed = MEBIBYTE,
            ),
        )

        card("minutes.iso")
            .assert(hasText("17 min left", substring = true))
            .assert(!hasText("sec", substring = true))
        card("hours.iso").assert(hasText("2 hr 5 min left", substring = true))
    }

    @Test
    fun `the date shows beside the state`() {
        showCards(finished)

        compose.onNodeWithText("ago", substring = true, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 2f)
    fun `the date gives way when the state would be cut`() {
        showCards(finished)

        compose.onNodeWithText("Finished", substring = true, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("ago", substring = true, useUnmergedTree = true).isDisplayed() shouldBe false
    }

    @Test
    fun `a finished download keeps a full bar`() {
        showCards(finished)

        card("finished.mp3").assert(hasText("Finished", substring = true))
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(1f, 0f..1f)), useUnmergedTree = true)
            .assertExists()
    }

    @Test
    fun `a broken download tells why`() {
        val reason = DownloadErrorReason(
            title = "Server refused",
            description = "",
            suggestion = "",
            throwableName = "IOException",
            throwableMessage = null,
        )
        showCards(running.copy(status = brokenByNetwork), errorReasons = mapOf(1L to reason))

        card("running.mkv").assert(hasText("Server refused", substring = true))
    }

    @Test
    fun `a tap opens or toggles the download`() {
        showCards(running, finished)

        card("finished.mp3").performClick()

        opened shouldContainExactly listOf(2L)
        selectedIds.shouldBeEmpty()
    }

    @Test
    fun `a long press starts a selection, then taps add and remove cards`() {
        showCards(running, finished, unfinishedDownload(pausedByUser, id = 3, name = "paused.zip"))

        card("running.mkv").performTouchInput { longClick() }
        card("finished.mp3").performClick()
        selectedIds shouldContainExactly listOf(1L, 2L)
        card("finished.mp3").assertIsSelected()
        card("paused.zip").assertIsNotSelected()

        card("running.mkv").performClick()

        selectedIds shouldContainExactly listOf(2L)
        opened.shouldBeEmpty()
    }

    @Test
    fun `Back leaves the selection, not the screen`() {
        showCards(running)
        card("running.mkv").performTouchInput { longClick() }

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        selectedIds.shouldBeEmpty()
        card("running.mkv").assertIsDisplayed()
    }

    @Test
    fun `without any download the screen explains how to start`() {
        showCards()

        compose.onNodeWithText("Nothing here yet").assertIsDisplayed()
        compose.onNodeWithText("Paste a link in the bar above to start a download.").assertIsDisplayed()
    }

    @Test
    fun `a filter that finds nothing does not pretend there is no download`() {
        showCards(isFiltered = true)

        compose.onNodeWithText("List is empty!").assertIsDisplayed()
        compose.onNodeWithText("Nothing here yet").assertDoesNotExist()
    }
}
