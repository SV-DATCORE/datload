package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.datload.shared.downloaderinui.edit.CanEditDownloadResult
import com.svdatcore.datload.shared.downloaderinui.edit.CanEditWarnings
import com.svdatcore.datload.shared.downloaderinui.edit.DownloadConflictDetector
import com.svdatcore.datload.shared.torrent.HASH
import com.svdatcore.datload.shared.torrent.MAGNET
import com.svdatcore.datload.shared.torrent.album
import com.svdatcore.datload.shared.torrent.download.FakeTorrentEngine
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadCredentials
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadItem
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow

private const val OTHER_MAGNET = "magnet:?xt=urn:btih:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"

class TorrentEditDownloadInputsTest : FunSpec({
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    afterSpec { scope.cancel() }
    val paused = TorrentDownloadItem(
        id = 7, folder = "out", name = "Album", link = MAGNET, dateAdded = 1,
        contentLength = 60, status = DownloadStatus.Paused,
    )

    fun edit(
        item: TorrentDownloadItem = paused,
        isNameTaken: Boolean = false,
        bench: TorrentUiBench = TorrentUiBench(),
    ): TorrentEditDownloadInputs {
        val conflicts = mockk<DownloadConflictDetector> { every { checkAlreadyExists(any(), any()) } returns isNameTaken }
        return bench.downloaderInUi.createEditDownloadInputs(
            currentDownloadItem = MutableStateFlow(item),
            editedDownloadItem = MutableStateFlow(item),
            conflictDetector = conflicts,
            scope = scope,
        )
    }

    suspend fun TorrentEditDownloadInputs.shouldBecome(result: CanEditDownloadResult) {
        eventually(5.seconds) { canEditDownloadResult.value shouldBe result }
    }

    test("nothing to save until something changes") {
        edit().shouldBecome(CanEditDownloadResult.NothingChanged)
    }

    test("other files can be chosen before the end") {
        val inputs = edit()
        val files = inputs.files.shouldNotBeNull()
        eventually(5.seconds) { files.files.value.size shouldBe 3 }
        files.select(files.files.value.last(), isWanted = false)
        inputs.shouldBecome(CanEditDownloadResult.CanEdit(emptyList()))

        val target = paused.copy(status = DownloadStatus.Downloading, contentLength = 500)
        inputs.applyEditedItemTo(target)
        target.selectedFiles shouldBe listOf(0, 1)
        target.status shouldBe DownloadStatus.Downloading
        target.contentLength shouldBe 500
        paused.selectedFiles shouldBe null
    }

    test("shows the files that are already known, even when nobody answers any more") {
        val engine = FakeTorrentEngine(onFetch = { awaitCancellation() })
        val bench = TorrentUiBench(engine, savedMetadata = { id -> album().takeIf { id == 7L } })
        val inputs = edit(bench = bench)
        eventually(5.seconds) { inputs.files.shouldNotBeNull().files.value.size shouldBe 3 }
        inputs.setLink("magnet:?xt=urn:btih:$HASH&tr=https://tracker.example")
        inputs.shouldBecome(CanEditDownloadResult.CanEdit(emptyList()))
        engine.fetched.size shouldBe 0

        inputs.setLink(OTHER_MAGNET)
        eventually(5.seconds) { engine.fetched.toList() shouldBe listOf(OTHER_MAGNET) }
        inputs.files.shouldNotBeNull().files.value.size shouldBe 0
    }

    test("a finished download keeps its files") {
        edit(paused.copy(status = DownloadStatus.Completed)).files shouldBe null
    }

    test("another link to the same torrent keeps what was received and the chosen files") {
        val inputs = edit(paused.copy(selectedFiles = listOf(1)))
        inputs.setLink("magnet:?xt=urn:btih:$HASH&tr=https://tracker.example")
        inputs.shouldBecome(CanEditDownloadResult.CanEdit(emptyList()))
        inputs.credentials.value.selectedFiles shouldBe listOf(1)

        inputs.importCredentials(TorrentDownloadCredentials("magnet:?xt=urn:btih:$HASH"))
        inputs.credentials.value.selectedFiles shouldBe listOf(1)
    }

    test("another torrent warns that the download starts again") {
        val inputs = edit(paused.copy(selectedFiles = listOf(1)))
        inputs.setLink(OTHER_MAGNET)
        inputs.shouldBecome(CanEditDownloadResult.CanEdit(listOf(CanEditWarnings.DownloadedPartIsLost)))
        inputs.credentials.value.selectedFiles shouldBe null

        val notStarted = edit(paused.copy(status = DownloadStatus.Added))
        notStarted.setLink(OTHER_MAGNET)
        notStarted.shouldBecome(CanEditDownloadResult.CanEdit(emptyList()))
    }

    test("refuses what can't be downloaded or saved") {
        val notTorrent = edit()
        notTorrent.setLink("https://example.org/video")
        notTorrent.shouldBecome(CanEditDownloadResult.InvalidURL)

        val wrongName = edit()
        wrongName.setName("a/b?")
        wrongName.shouldBecome(CanEditDownloadResult.InvalidFileName)

        val taken = edit(isNameTaken = true)
        taken.setName("Other")
        taken.shouldBecome(CanEditDownloadResult.FileNameAlreadyExists)
    }
})
