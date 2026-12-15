package com.svdatcore.datload.android.pages.home.sections.cards

import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.datload.android.pages.home.MEBIBYTE
import com.svdatcore.datload.android.pages.home.brokenByNetwork
import com.svdatcore.datload.android.pages.home.finishedDownload
import com.svdatcore.datload.android.pages.home.pausedByUser
import com.svdatcore.datload.android.pages.home.unfinishedDownload
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.Test

class DownloadCardStateTest {
    private val running = unfinishedDownload(
        status = DownloadJobStatus.Downloading,
        size = 100 * MEBIBYTE,
        downloaded = 62 * MEBIBYTE,
        speed = MEBIBYTE,
    )

    @Test
    fun `a running download shows its size, its speed and the time left`() {
        cardMetaOf(running) shouldContainExactly listOf(CardMeta.Size, CardMeta.Speed, CardMeta.TimeLeft)
    }

    @Test
    fun `the time left is hidden while it is unknown`() {
        cardMetaOf(running.copy(speed = 0)) shouldContainExactly listOf(CardMeta.Size, CardMeta.Speed)
    }

    @Test
    fun `a download waiting for its turn shows its status instead of a speed`() {
        cardMetaOf(running.copy(isWaiting = true)) shouldContainExactly listOf(CardMeta.Size, CardMeta.Status)
    }

    @Test
    fun `a paused, broken or starting download shows its size and its status`() {
        listOf(pausedByUser, brokenByNetwork, DownloadJobStatus.IDLE, DownloadJobStatus.Resuming).forEach {
            cardMetaOf(running.copy(status = it)) shouldContainExactly listOf(CardMeta.Size, CardMeta.Status)
        }
    }

    @Test
    fun `a finished download says so first`() {
        cardMetaOf(finishedDownload()) shouldContainExactly listOf(CardMeta.Status, CardMeta.Size)
    }

    @Test
    fun `the bar of a finished download is full`() {
        cardPercentOf(finishedDownload()) shouldBe 100
    }

    @Test
    fun `the bar of an unfinished download follows what is already downloaded`() {
        cardPercentOf(running) shouldBe 62
        cardPercentOf(running.copy(status = pausedByUser)) shouldBe 62
    }

    @Test
    fun `the bar follows the file being prepared, not the download`() {
        cardPercentOf(running.copy(status = DownloadJobStatus.PreparingFile(8))) shouldBe 8
        cardPercentOf(running.copy(status = DownloadJobStatus.PreparingFile(null))) shouldBe null
    }

    @Test
    fun `a download of unknown size has no percentage and shows what is already downloaded`() {
        val unknownSize = running.copy(contentLength = IDownloadItem.LENGTH_UNKNOWN)

        cardPercentOf(unknownSize) shouldBe null
        cardSizeOf(unknownSize) shouldBe 62 * MEBIBYTE
    }

    @Test
    fun `a download of unknown size that has not started keeps an unknown size`() {
        val notStarted = unfinishedDownload(DownloadJobStatus.IDLE, size = IDownloadItem.LENGTH_UNKNOWN)

        cardSizeOf(notStarted) shouldBe IDownloadItem.LENGTH_UNKNOWN
    }

    @Test
    fun `a download of known size shows its full size`() {
        cardSizeOf(running) shouldBe 100 * MEBIBYTE
        cardSizeOf(finishedDownload(size = 0)) shouldBe 0
    }

    @Test
    fun `the tap announced to screen readers is the one that will happen`() {
        cardActionOf(finishedDownload()) shouldBe CardAction.Open
        cardActionOf(running) shouldBe CardAction.Pause
        cardActionOf(running.copy(status = DownloadJobStatus.IDLE, isWaiting = true)) shouldBe CardAction.Pause
        cardActionOf(running.copy(status = pausedByUser)) shouldBe CardAction.Resume
        cardActionOf(running.copy(status = brokenByNetwork)) shouldBe CardAction.Resume
    }
}
