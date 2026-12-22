package com.svdatcore.datload.shared.updater

import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadItem
import com.svdatcore.core.downloader.monitor.IDownloadItemState
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.updatechecker.UpdateSource
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.time.Duration.Companion.seconds

class UpdateDownloaderViaDownloadSystemTest : FunSpec({
    test("an update that is already downloaded is ready at once") {
        val folder = tempdir()
        val file = folder.resolve("Datload.zip").apply { writeText("update") }
        val item = HttpDownloadItem(id = 3, link = "https://example.com/a", folder = folder.path, name = file.name)
        val itemState = mockk<IDownloadItemState> {
            every { id } returns item.id
            every { name } returns file.name
            every { saveLocation } returns folder.path
            every { getFullPath() } returns file
        }
        val finished = MutableSharedFlow<Unit>()
        val downloadSystem = mockk<DownloadSystem> {
            coEvery { getDownloadItemsByFolder(folder.path) } returns listOf(itemState)
            coEvery { getDownloadItemById(item.id) } returns item
            every { getDownloadFile(item) } returns file
            coEvery { downloadMonitor.waitForDownloadToFinishOrCancel(item.id) } coAnswers { finished.first() }
            // nothing is left to download: it is over before this function returns
            coEvery { manualResume(item.id, any()) } coAnswers {
                finished.emit(Unit)
                true
            }
        }

        runTest(timeout = 5.seconds) {
            val source = UpdateSource.DirectDownloadLink("https://example.com/a", file.name, null, null)
            UpdateDownloaderViaDownloadSystem(downloadSystem) { folder }.downloadUpdateFile(source) shouldBe file
        }
        coVerify(exactly = 0) { downloadSystem.reset(any()) }
    }
})
