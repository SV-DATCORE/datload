package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.datload.desktop.youtube.format.AudioCodec
import com.svdatcore.datload.desktop.youtube.format.VideoContainer
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.shared.ui.configurable.item.EnumConfigurable
import com.svdatcore.datload.shared.ui.configurable.item.StringConfigurable
import com.svdatcore.datload.shared.ui.configurable.item.ToggleableSpeedLimitConfigurable
import com.svdatcore.datload.shared.util.perhostsettings.PerHostSettingsItem
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.time.Duration.Companion.seconds

class YouTubeNewDownloadInputsTest : FunSpec({
    val mp3 = YouTubeFormat.Audio(AudioCodec.MP3)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    afterSpec { scope.cancel() }
    val folder = tempdir()

    fun UiTestBench.inputs(link: String = VIDEO_LINK) = downloaderInUi.createNewDownloadInputs(
        initialCredentials = downloaderInUi.createMinimumCredentials(link),
        initialFolder = folder.path,
        initialName = "",
        downloadSystem = downloadSystem,
        scope = scope,
    )

    test("a pasted link becomes a complete download") {
        val inputs = UiTestBench(scope).inputs()
        eventually(5.seconds) {
            inputs.name.value shouldBe "Titre.mp4"
            inputs.newDownloadUiChecker.canAdd.value shouldBe true
        }
        val item = inputs.downloadItem.value
        item.link shouldBe VIDEO_LINK
        item.folder shouldBe folder.path
        item.name shouldBe "Titre.mp4"
        item.format shouldBe YouTubeFormat.default
        item.duration shouldBe 60.0
        item.status shouldBe DownloadStatus.Added
        inputs.downloadJobConfig.value shouldBe null
    }

    test("choosing music renames the file and is remembered for the next link") {
        val bench = UiTestBench(scope)
        val inputs = bench.inputs()
        eventually(5.seconds) { inputs.name.value shouldBe "Titre.mp4" }
        inputs.name.value = "Ma chanson.mp4"
        inputs.format.value = mp3
        eventually(5.seconds) {
            inputs.name.value shouldBe "Ma chanson.mp3"
            bench.formatMemory.value.selected shouldBe mp3
        }
        inputs.downloadItem.value.format shouldBe mp3
        bench.inputs().format.value shouldBe mp3
    }

    test("the format can be chosen in the list of settings, where each download of a batch has its own") {
        val inputs = UiTestBench(scope).inputs()
        val (type, resolution, bitrate) = inputs.configurableList.filterIsInstance<EnumConfigurable<Any?>>()
        resolution.visible.value shouldBe true
        bitrate.visible.value shouldBe false
        resolution.set(720) shouldBe true
        inputs.format.value shouldBe YouTubeFormat.Video(VideoContainer.MP4, 720)
        type.set(mp3) shouldBe true
        inputs.format.value shouldBe mp3
        resolution.visible.value shouldBe false
        bitrate.visible.value shouldBe true
        bitrate.set(192) shouldBe true
        inputs.format.value shouldBe mp3.copy(bitrateKbps = 192)
        type.set(YouTubeFormat.Audio(AudioCodec.FLAC))
        bitrate.visible.value shouldBe false
    }

    test("the other settings of a download are kept") {
        val inputs = UiTestBench(scope).inputs()
        inputs.configurableList.filterIsInstance<ToggleableSpeedLimitConfigurable>().single().set(5000)
        inputs.configurableList.filterIsInstance<StringConfigurable>().single().set("https://example.org/page")
        inputs.downloadItem.value.speedLimit shouldBe 5000
        inputs.downloadItem.value.downloadPage shouldBe "https://example.org/page"
        inputs.applyHostSettingsToExtraConfig(PerHostSettingsItem(host = "youtube.com", speedLimit = 900))
        inputs.downloadItem.value.speedLimit shouldBe 900
    }
})
