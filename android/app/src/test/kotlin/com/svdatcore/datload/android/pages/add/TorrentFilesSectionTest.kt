package com.svdatcore.datload.android.pages.add

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.svdatcore.datload.android.ComposeScreenTest
import com.svdatcore.datload.shared.torrent.metadata.TorrentFile
import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadata
import com.svdatcore.datload.shared.torrent.ui.TorrentFileSelection
import com.svdatcore.datload.shared.torrent.ui.TorrentFilesSection
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test

class TorrentFilesSectionTest : ComposeScreenTest() {
    private val chosen = MutableStateFlow<List<Int>?>(null)

    private fun show(vararg paths: String) {
        val metadata = TorrentMetadata(
            infoHash = "dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c",
            name = "Album",
            isFolder = true,
            files = paths.mapIndexed { index, path -> TorrentFile(index, path, 2048) },
        )
        setScreen { TorrentFilesSection(TorrentFileSelection(MutableStateFlow(metadata), chosen)) }
    }

    @Test
    fun `each file can be left out`() {
        show("one.mp3", "two.mp3")
        compose.onNodeWithText("2 of 2 files", substring = true).assertExists()

        compose.onNodeWithText("one.mp3").assertIsOn().performClick()

        compose.onNodeWithText("one.mp3").assertIsOff()
        compose.onNodeWithText("two.mp3").assertIsOn()
        chosen.value shouldBe listOf(1)
    }

    @Test
    fun `all the files at once`() {
        show("one.mp3", "two.mp3")
        val all = compose.onNodeWithText("All the files")

        all.assertIsOn().performClick()
        chosen.value shouldBe emptyList()
        compose.onNodeWithText("two.mp3").assertIsOff()

        all.assertIsOff().performClick()
        chosen.value shouldBe null
        compose.onNodeWithText("two.mp3").assertIsOn()
    }

    @Test
    fun `there is nothing to choose in a torrent of one file`() {
        show("film.mkv")
        compose.onNodeWithText("film.mkv").assertDoesNotExist()
    }
}
