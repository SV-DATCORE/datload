package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.datload.shared.torrent.MAGNET
import com.svdatcore.datload.shared.torrent.TestFolders
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import com.svdatcore.datload.shared.torrent.download.FakeTorrentEngine
import com.svdatcore.datload.shared.torrent.singleFile
import com.svdatcore.datload.shared.torrent.torrentOf
import com.svdatcore.datload.shared.ui.configurable.item.StringConfigurable
import com.svdatcore.datload.shared.ui.configurable.item.ToggleableSpeedLimitConfigurable
import com.svdatcore.datload.shared.util.perhostsettings.PerHostSettingsItem
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class TorrentNewDownloadInputsTest : FunSpec({
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    val folders = TestFolders()
    afterSpec {
        scope.cancel()
        folders.deleteAll()
    }

    fun TorrentUiBench.inputs(link: String = MAGNET) = downloaderInUi.createNewDownloadInputs(
        initialCredentials = downloaderInUi.createMinimumCredentials(link),
        initialFolder = folders.create().path,
        initialName = "",
        downloadSystem = downloadSystem,
        scope = scope,
    )

    test("a magnet link can be added before anybody has answered") {
        val answer = CompletableDeferred<Unit>()
        val inputs = TorrentUiBench(FakeTorrentEngine(torrentOf(singleFile()), onFetch = { answer.await() })).inputs()
        eventually(5.seconds) {
            inputs.name.value shouldBe "Album"
            inputs.newDownloadUiChecker.canAdd.value shouldBe true
            inputs.newDownloadUiChecker.gettingResponseInfo.value shouldBe true
        }
        inputs.downloadItem.value.contentLength shouldBe IDownloadItem.LENGTH_UNKNOWN

        answer.complete(Unit)
        eventually(5.seconds) {
            inputs.name.value shouldBe "ubuntu.iso"
            inputs.downloadItem.value.contentLength shouldBe 60
        }
        // a single file leaves nothing to choose
        inputs.files.files.value shouldBe emptyList()
        val item = inputs.downloadItem.value
        item.link shouldBe MAGNET
        item.name shouldBe "ubuntu.iso"
        item.status shouldBe DownloadStatus.Added
        item.selectedFiles shouldBe null
        inputs.downloadJobConfig.value shouldBe null
    }

    test("choosing the files changes the size and keeps the name typed by the user") {
        val inputs = TorrentUiBench().inputs()
        eventually(5.seconds) { inputs.files.files.value.size shouldBe 3 }
        inputs.name.value = "My album"
        val (song, front) = inputs.files.files.value

        inputs.files.select(front, isWanted = false)
        inputs.downloadItem.value.selectedFiles shouldBe listOf(0, 2)
        eventually(5.seconds) { inputs.downloadItem.value.contentLength shouldBe 40 }

        inputs.files.selectAll(areWanted = false)
        inputs.files.selected.value shouldBe emptySet()
        eventually(5.seconds) { inputs.newDownloadUiChecker.canAdd.value shouldBe false }

        inputs.files.select(song, isWanted = true)
        eventually(5.seconds) {
            inputs.newDownloadUiChecker.canAdd.value shouldBe true
            inputs.downloadItem.value.contentLength shouldBe 10
        }

        inputs.files.selectAll(areWanted = true)
        inputs.downloadItem.value.selectedFiles shouldBe null
        inputs.downloadItem.value.name shouldBe "My album"
    }

    test("another link forgets the files of the previous torrent") {
        val inputs = TorrentUiBench().inputs()
        eventually(5.seconds) { inputs.files.files.value.size shouldBe 3 }
        inputs.files.select(inputs.files.files.value.first(), isWanted = false)

        val other = "magnet:?xt=urn:btih:${"b".repeat(40)}&dn=Other"
        inputs.setCredentials(inputs.credentials.value.withLink(other))
        inputs.downloadItem.value.selectedFiles shouldBe null
        eventually(5.seconds) { inputs.downloadItem.value.link shouldBe other }
    }

    test("says why a torrent can't be read") {
        speak("en_US")
        val engine = FakeTorrentEngine(onFetch = { throw TorrentException(TorrentFailure.NO_PEERS, "nobody") })
        val inputs = TorrentUiBench(engine).inputs()
        eventually(5.seconds) { inputs.newDownloadUiChecker.lastErrorReason.value shouldNotBe null }
        // somebody may share it later
        inputs.newDownloadUiChecker.canAdd.value shouldBe true
    }

    test("the other settings of a download are kept") {
        val inputs = TorrentUiBench().inputs()
        inputs.configurableList.filterIsInstance<ToggleableSpeedLimitConfigurable>().single().set(5000)
        inputs.configurableList.filterIsInstance<StringConfigurable>().single().set("https://example.org/page")
        inputs.downloadItem.value.speedLimit shouldBe 5000
        inputs.downloadItem.value.downloadPage shouldBe "https://example.org/page"
        inputs.applyHostSettingsToExtraConfig(PerHostSettingsItem(host = "example.org", speedLimit = 900))
        inputs.downloadItem.value.speedLimit shouldBe 900
    }
})
