package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import com.svdatcore.datload.desktop.youtube.download.FakeEngine
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadCredentials
import com.svdatcore.datload.desktop.youtube.format.AudioCodec
import com.svdatcore.datload.desktop.youtube.format.VideoContainer
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.desktop.youtube.videoInfo
import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

private const val LINK = "https://youtu.be/aqz-KE-bpKQ"
private const val OTHER_LINK = "https://youtu.be/jNQXAC9IVRw"

class YouTubeLinkCheckerTest : FunSpec({
    val mp3 = YouTubeFormat.Audio(AudioCodec.MP3)
    fun checker(link: String = LINK, engine: FakeEngine = FakeEngine(info = { videoInfo(videoId = it.videoId) })) =
        YouTubeLinkChecker(YouTubeDownloadCredentials(link), engine)

    test("has a valid name before YouTube answers, then the title of the video") {
        val checker = checker()
        checker.suggestedName.value shouldBe "YouTube aqz-KE-bpKQ.mp4"
        checker.check()
        checker.suggestedName.value shouldBe "Titre.mp4"
        checker.responseInfo.value!!.resumeSupport shouldBe true
        checker.responseInfo.value!!.isSuccessFul shouldBe true
    }

    test("the size follows the format without asking anything") {
        val checker = checker()
        checker.downloadSize.value.shouldBeNull()
        checker.check()
        checker.downloadSize.value shouldBe DownloadSize.Bytes(1080 * 1000L + 5000)
        checker.credentials.value = checker.credentials.value.copy(format = YouTubeFormat.Video(VideoContainer.MP4, 480))
        checker.downloadSize.value shouldBe DownloadSize.Bytes(480 * 1000L + 5000)
        checker.credentials.value = checker.credentials.value.copy(format = mp3)
        checker.downloadSize.value shouldBe DownloadSize.Bytes(5000)
    }

    test("a new format does not suggest a name again, it would erase the one typed by the user") {
        val checker = checker()
        checker.check()
        checker.credentials.value = checker.credentials.value.copy(format = mp3)
        checker.check()
        checker.suggestedName.value shouldBe "Titre.mp4"
    }

    test("another video forgets the previous one") {
        var answer = videoInfo("Premier")
        val checker = checker(engine = FakeEngine(info = { answer }))
        checker.check()
        answer = videoInfo("Second", videoId = "jNQXAC9IVRw")
        checker.credentials.value = YouTubeDownloadCredentials(OTHER_LINK, format = mp3)
        checker.check()
        checker.suggestedName.value shouldBe "Second.mp3"
        checker.formatOptions.value!!.resolutionsFor(VideoContainer.MP4).map { it.resolution } shouldBe listOf(1080, 480)
    }

    test("an answer about the previous link is ignored") {
        val checker = checker(link = OTHER_LINK, engine = FakeEngine(info = { videoInfo("Premier") }))
        checker.check()
        checker.suggestedName.value shouldBe "YouTube jNQXAC9IVRw.mp4"
        checker.formatOptions.value.shouldBeNull()
    }

    test("a check replaced by another one leaves no error behind") {
        val checker = checker(engine = FakeEngine(info = { awaitCancellation() }))
        val results = mutableListOf<Result<YouTubeResponseInfo>?>()
        coroutineScope {
            val observer = launch(start = CoroutineStart.UNDISPATCHED) { checker.responseResult.collect { results += it } }
            val check = launch(start = CoroutineStart.UNDISPATCHED) { checker.check() }
            checker.isLoading.value shouldBe true
            check.cancelAndJoin()
            yield()
            observer.cancel()
        }
        results shouldBe listOf(null)

        checker.credentials.value = YouTubeDownloadCredentials("")
        checker.check()
        checker.isLoading.value shouldBe false
    }

    test("a link that is not a video is refused without calling YouTube") {
        val checker = checker(link = "https://www.youtube.com/@channel")
        checker.suggestedName.value.shouldBeNull()
        checker.check()
        val error = checker.responseResult.value!!.exceptionOrNull().shouldBeInstanceOf<YouTubeException>()
        error.failure shouldBe YouTubeFailure.INVALID_LINK
    }

    test("a live stream is announced before the download is added") {
        val checker = checker(engine = FakeEngine(info = { videoInfo(isLive = true) }))
        checker.check()
        val response = checker.responseInfo.value!!
        response.isSuccessFul shouldBe false
        response.unsuccessFullException.shouldBeInstanceOf<YouTubeException>().failure shouldBe YouTubeFailure.LIVE
    }
})
