package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadCredentials
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadItem
import com.svdatcore.datload.desktop.youtube.format.AudioCodec
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.shared.downloaderinui.edit.CanEditDownloadResult
import com.svdatcore.datload.shared.downloaderinui.edit.CanEditWarnings
import com.svdatcore.datload.shared.downloaderinui.edit.DownloadConflictDetector
import com.svdatcore.datload.shared.ui.configurable.item.EnumConfigurable
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Duration.Companion.seconds

class YouTubeEditDownloadInputsTest : FunSpec({
    val mp3 = YouTubeFormat.Audio(AudioCodec.MP3)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    afterSpec { scope.cancel() }
    val paused = YouTubeDownloadItem(
        id = 7, folder = "out", name = "Titre.mp4", link = VIDEO_LINK, dateAdded = 1,
        contentLength = 100, status = DownloadStatus.Paused,
    )

    fun edit(item: YouTubeDownloadItem = paused, isNameTaken: Boolean = false): YouTubeEditDownloadInputs {
        val conflicts = mockk<DownloadConflictDetector> { every { checkAlreadyExists(any(), any()) } returns isNameTaken }
        return UiTestBench(scope).downloaderInUi.createEditDownloadInputs(
            currentDownloadItem = MutableStateFlow(item),
            editedDownloadItem = MutableStateFlow(item),
            conflictDetector = conflicts,
            scope = scope,
        )
    }

    suspend fun YouTubeEditDownloadInputs.shouldBecome(result: CanEditDownloadResult) {
        eventually(5.seconds) { canEditDownloadResult.value shouldBe result }
    }

    test("nothing to save until something changes") {
        edit().shouldBecome(CanEditDownloadResult.NothingChanged)
    }

    test("another format changes the name and warns that the download starts again") {
        val inputs = edit()
        inputs.format.value = mp3
        inputs.name.value shouldBe "Titre.mp3"
        inputs.shouldBecome(CanEditDownloadResult.CanEdit(listOf(CanEditWarnings.DownloadedPartIsLost)))
        val target = paused.copy(status = DownloadStatus.Downloading, contentLength = 500)
        inputs.applyEditedItemTo(target)
        target.format shouldBe mp3
        target.name shouldBe "Titre.mp3"
        target.status shouldBe DownloadStatus.Downloading
        target.contentLength shouldBe 500
        paused.format shouldBe YouTubeFormat.default
    }

    test("a download that has not started loses nothing") {
        val inputs = edit(paused.copy(status = DownloadStatus.Added, contentLength = -1))
        inputs.format.value = mp3
        inputs.shouldBecome(CanEditDownloadResult.CanEdit(emptyList()))
    }

    test("another address of the same video keeps what was received") {
        val inputs = edit()
        inputs.setLink("https://www.youtube.com/watch?v=aqz-KE-bpKQ")
        inputs.shouldBecome(CanEditDownloadResult.CanEdit(emptyList()))
    }

    test("a link to another site is refused") {
        val inputs = edit()
        inputs.setLink("https://example.org/video")
        inputs.shouldBecome(CanEditDownloadResult.InvalidURL)
    }

    test("a wrong name or the one of another file is refused") {
        val inputs = edit()
        inputs.setName("a/b?.mp4")
        inputs.shouldBecome(CanEditDownloadResult.InvalidFileName)
        val taken = edit(isNameTaken = true)
        taken.setName("Autre.mp4")
        taken.shouldBecome(CanEditDownloadResult.FileNameAlreadyExists)
    }

    test("a finished download keeps its format: the file is already there") {
        val inputs = edit(paused.copy(status = DownloadStatus.Completed))
        inputs.configurableList.filterIsInstance<EnumConfigurable<*>>().forEach { it.enabled.value shouldBe false }
        inputs.importCredentials(YouTubeDownloadCredentials(VIDEO_LINK, format = mp3))
        inputs.format.value shouldBe YouTubeFormat.default
        inputs.name.value shouldBe "Titre.mp4"
    }

    test("a link sent by the browser keeps the format chosen here") {
        val inputs = edit(paused.copy(format = mp3, name = "Titre.mp3"))
        inputs.importCredentials(YouTubeDownloadCredentials("https://youtu.be/jNQXAC9IVRw"))
        inputs.credentials.value shouldBe YouTubeDownloadCredentials("https://youtu.be/jNQXAC9IVRw", format = mp3)
    }
})
