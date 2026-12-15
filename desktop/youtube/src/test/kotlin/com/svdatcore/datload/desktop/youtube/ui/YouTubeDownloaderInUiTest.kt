package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import com.svdatcore.core.downloader.monitor.DurationBasedProcessingDownloadItemState
import com.svdatcore.core.downloader.monitor.ProcessingDownloadItemFactoryInputs
import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import com.svdatcore.datload.desktop.youtube.download.FakeEngine
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadCredentials
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadItem
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadJob
import com.svdatcore.datload.desktop.youtube.format.AudioCodec
import com.svdatcore.datload.desktop.youtube.format.YouTubeFileName
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.desktop.youtube.tools.ToolboxState
import com.svdatcore.datload.desktop.youtube.tools.YouTubeToolbox
import com.svdatcore.datload.shared.downloaderinui.BasicDownloadItem
import com.svdatcore.datload.shared.pages.adddownload.AddDownloadCredentialsInUiProps
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class YouTubeDownloaderInUiTest : FunSpec({
    val mp3 = YouTubeFormat.Audio(AudioCodec.MP3)

    test("takes the links of videos and leaves the others to the usual downloaders") {
        runTest {
            val ui = UiTestBench(backgroundScope).downloaderInUi
            ui.supportsThisLink(VIDEO_LINK) shouldBe true
            ui.supportsThisLink("https://www.youtube.com/playlist?list=PL123") shouldBe false
            ui.supportsThisLink("https://example.org/video.mp4") shouldBe false
            ui.acceptDownloadCredentials(YouTubeDownloadCredentials(VIDEO_LINK)) shouldBe true
            ui.acceptDownloadCredentials(HttpDownloadCredentials(VIDEO_LINK)) shouldBe false
        }
    }

    test("a download added without any window uses the last format and a valid name") {
        runTest {
            val bench = UiTestBench(backgroundScope)
            bench.formatMemory.value = bench.formatMemory.value.remember(mp3)
            val credentials = bench.downloaderInUi.createMinimumCredentials(VIDEO_LINK)
            val item = bench.downloaderInUi.createBareDownloadItem(
                credentials, BasicDownloadItem(folder = "out", name = "watch?v=aqz-KE-bpKQ", speedLimit = 10),
            )
            item.format shouldBe mp3
            item.name shouldBe "YouTube aqz-KE-bpKQ.mp3"
            item.speedLimit shouldBe 10
            shouldThrow<YouTubeException> {
                bench.downloaderInUi.createBareDownloadItem(
                    YouTubeDownloadCredentials("https://example.org"), BasicDownloadItem("out", "a"),
                )
            }
        }
    }

    test("a video sent by the browser becomes a YouTube download, its page's name and headers are dropped") {
        runTest {
            val bench = UiTestBench(backgroundScope)
            bench.formatMemory.value = bench.formatMemory.value.remember(mp3)
            val page = "https://www.youtube.com/watch?v=aqz-KE-bpKQ"
            val received = AddDownloadCredentialsInUiProps(
                HttpDownloadCredentials(VIDEO_LINK, headers = mapOf("Cookie" to "secret"), downloadPage = page),
                AddDownloadCredentialsInUiProps.Configs("watch.html"),
            )
            bench.downloaderInUi.recognizeVideo(received) shouldBe AddDownloadCredentialsInUiProps(
                YouTubeDownloadCredentials(VIDEO_LINK, downloadPage = page, format = mp3),
            )
        }
    }

    test("a link received while a download is edited only counts when it is a video") {
        runTest {
            val ui = UiTestBench(backgroundScope).downloaderInUi
            val own = YouTubeDownloadCredentials(VIDEO_LINK, format = mp3)
            ui.adaptCredentials(own) shouldBe own
            ui.adaptCredentials(HttpDownloadCredentials(VIDEO_LINK)) shouldBe ui.createMinimumCredentials(VIDEO_LINK)
            ui.adaptCredentials(HttpDownloadCredentials("https://example.org/a.zip")) shouldBe null
        }
    }

    test("the other links are left as they came") {
        runTest {
            val ui = UiTestBench(backgroundScope).downloaderInUi
            val file = AddDownloadCredentialsInUiProps(
                HttpDownloadCredentials("https://example.org/a.zip"), AddDownloadCredentialsInUiProps.Configs("b.zip"),
            )
            ui.recognizeVideo(file) shouldBe file
            val chosen = AddDownloadCredentialsInUiProps(YouTubeDownloadCredentials(VIDEO_LINK, format = mp3))
            ui.recognizeVideo(chosen) shouldBe chosen
        }
    }

    test("a download without any window takes its name from the title") {
        runTest {
            val credentials = YouTubeDownloadCredentials(VIDEO_LINK, format = mp3)
            val bench = UiTestBench(backgroundScope)
            val title = bench.engine.fetchInfo(credentials.requireYouTubeLink()).title
            bench.downloaderInUi.findName(credentials) shouldBe YouTubeFileName.create(title, mp3)
            bench.downloaderInUi.findName(HttpDownloadCredentials(VIDEO_LINK)) shouldBe null
            bench.downloaderInUi.findName(YouTubeDownloadCredentials("https://example.org")) shouldBe null
        }
    }

    test("without the title the download is still added") {
        runTest {
            val offline = FakeEngine(info = { throw YouTubeException(YouTubeFailure.NETWORK, "offline") })
            val ui = UiTestBench(backgroundScope, engine = offline).downloaderInUi
            ui.findName(YouTubeDownloadCredentials(VIDEO_LINK)) shouldBe null
        }
    }

    test("shows the progress, even when the total is not known yet") {
        fun state(received: Long, total: Long, status: DownloadJobStatus): DurationBasedProcessingDownloadItemState {
            val job = mockk<YouTubeDownloadJob> {
                every { id } returns 3
                every { downloadItem } returns YouTubeDownloadItem(
                    3, "out", "a.mp4", VIDEO_LINK, contentLength = total, dateAdded = 1, duration = 60.0,
                )
                every { getDownloadedSize() } returns received
                every { this@mockk.status } returns MutableStateFlow(status)
            }
            return YouTubeProcessingState.create(ProcessingDownloadItemFactoryInputs(job, speed = 10, isWaiting = false))
        }

        val halfway = state(50, 100, DownloadJobStatus.Downloading)
        halfway.percent shouldBe 50
        halfway.remainingTime shouldBe 5
        halfway.supportResume shouldBe true
        halfway.duration shouldBe 60.0
        state(50, -1, DownloadJobStatus.Downloading).percent shouldBe 0
        state(0, 0, DownloadJobStatus.Downloading).percent shouldBe 0
        state(120, 100, DownloadJobStatus.Downloading).percent shouldBe 100
        state(0, 100, DownloadJobStatus.Downloading).shouldBeInstanceOf<DurationBasedProcessingDownloadItemState>()
            .gotAnyProgress shouldBe false
    }

    test("installing the components tells the open windows to ask YouTube again") {
        runTest {
            val state = MutableStateFlow<ToolboxState>(ToolboxState.Missing(emptyList(), emptyList()))
            val toolbox = mockk<YouTubeToolbox> {
                every { this@mockk.state } returns state
                coEvery { install() } answers { state.value = ToolboxState.Ready(mockk()) }
            }
            val components = YouTubeComponents(toolbox, backgroundScope)
            var notified = 0
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler), CoroutineStart.UNDISPATCHED) {
                components.installed.collect { notified++ }
            }
            components.install()
            testScheduler.runCurrent()
            notified shouldBe 1
            components.install()
            testScheduler.runCurrent()
            coVerify(exactly = 1) { toolbox.install() }
        }
    }
})
