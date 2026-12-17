package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import com.svdatcore.core.downloader.monitor.DurationBasedProcessingDownloadItemState
import com.svdatcore.core.downloader.monitor.ProcessingDownloadItemFactoryInputs
import com.svdatcore.datload.shared.downloaderinui.BasicDownloadItem
import com.svdatcore.datload.shared.pages.adddownload.AddDownloadCredentialsInUiProps
import com.svdatcore.datload.shared.pages.adddownload.ImportOptions
import com.svdatcore.datload.shared.pages.adddownload.SilentImportOptions
import com.svdatcore.datload.shared.torrent.MAGNET
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadCredentials
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadItem
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadJob
import com.svdatcore.datload.shared.util.AddDownloadIntegrationRequestInUi
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

private const val TORRENT_URL = "https://example.org/files/ubuntu%20server.iso.torrent"

class TorrentDownloaderInUiTest : FunSpec({
    val downloader = TorrentUiBench().downloaderInUi
    fun received(link: String, name: String? = null) = AddDownloadCredentialsInUiProps(
        HttpDownloadCredentials(link = link, downloadPage = "https://example.org", headers = mapOf("Cookie" to "a=b")),
        AddDownloadCredentialsInUiProps.Configs(suggestedName = name),
    )

    fun bareItem(link: String, name: String) = downloader.createBareDownloadItem(
        TorrentDownloadCredentials(link),
        BasicDownloadItem(folder = "out", name = name),
    )

    test("supports the links that lead to a torrent") {
        downloader.supportsThisLink(MAGNET) shouldBe true
        downloader.supportsThisLink(TORRENT_URL) shouldBe true
        downloader.supportsThisLink(File("a.torrent").absolutePath) shouldBe true
        downloader.supportsThisLink("https://example.org/a.zip") shouldBe false
    }

    test("what the browser sends becomes a torrent, without the name of the .torrent file") {
        val recognized = downloader.recognizeTorrent(received(TORRENT_URL, name = "ubuntu server.iso.torrent"))
        recognized.credentials shouldBe TorrentDownloadCredentials(
            link = TORRENT_URL,
            downloadPage = "https://example.org",
            headers = mapOf("Cookie" to "a=b"),
        )
        recognized.extraConfig.suggestedName shouldBe null
        downloader.recognizeTorrent(received(MAGNET)).credentials.shouldBeInstanceOf<TorrentDownloadCredentials>()
    }

    test("the browser can't open the files of this computer") {
        val local = received(File("secret.torrent").absolutePath)
        downloader.recognizeTorrent(local) shouldBe local
        val ordinary = received("https://example.org/a.zip")
        downloader.recognizeTorrent(ordinary) shouldBe ordinary
    }

    test("a torrent that a website chose is never downloaded without the window") {
        val silent = ImportOptions(silentImport = SilentImportOptions(silentDownload = true))
        val ordinary = received("https://example.org/a.zip")
        fun recognize(vararg links: AddDownloadCredentialsInUiProps) =
            downloader.recognizeTorrents(AddDownloadIntegrationRequestInUi(links.toList(), silent))

        recognize(ordinary) shouldBe AddDownloadIntegrationRequestInUi(listOf(ordinary), silent)
        val request = recognize(ordinary, received(MAGNET))
        request.options shouldBe ImportOptions()
        request.addDownloadCredentials.map { it.credentials::class } shouldBe
                listOf(HttpDownloadCredentials::class, TorrentDownloadCredentials::class)
    }

    test("a download added without any window has a name") {
        downloader.findName(TorrentDownloadCredentials(MAGNET)) shouldBe "Album"
        downloader.findName(HttpDownloadCredentials("https://example.org/a.zip")) shouldBe null
        bareItem(MAGNET, name = "").name shouldBe "Album"
        bareItem(TORRENT_URL, name = "ubuntu server.iso.torrent").name shouldBe "ubuntu server.iso"
        bareItem(MAGNET, name = " My:album ").name shouldBe "My album"
        shouldThrow<TorrentException> { bareItem("https://example.org", name = "") }
    }

    test("the progress is the one of the chosen files") {
        fun stateOf(size: Long, received: Long): DurationBasedProcessingDownloadItemState {
            val item = TorrentDownloadItem(
                id = 3, folder = "out", name = "Album", link = MAGNET, dateAdded = 1, contentLength = size,
            )
            val job = mockk<TorrentDownloadJob> {
                every { id } returns 3
                every { downloadItem } returns item
                every { getDownloadedSize() } returns received
                every { status } returns MutableStateFlow(DownloadJobStatus.Downloading)
                every { peers } returns MutableStateFlow(12)
            }
            return downloader.createProcessingDownloadItemState(
                ProcessingDownloadItemFactoryInputs(job, speed = 10, isWaiting = false)
            ).shouldBeInstanceOf<DurationBasedProcessingDownloadItemState>()
        }
        val state = stateOf(size = 200, received = 50)
        state.percent shouldBe 25
        state.remainingTime shouldBe 15
        state.peers shouldBe 12
        // the size of a magnet link is not known at the beginning
        stateOf(size = -1, received = 0).percent shouldBe 0
    }
})
