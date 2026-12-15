package com.svdatcore.datload.desktop.youtube.download

import arrow.core.Some
import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import com.svdatcore.datload.desktop.youtube.format.AudioCodec
import com.svdatcore.datload.desktop.youtube.format.VideoContainer
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

class YouTubeDownloadItemTest : FunSpec({
    val link = "https://www.youtube.com/watch?v=aqz-KE-bpKQ"
    val item = YouTubeDownloadItem(
        id = 7, folder = "C:/d", name = "a.mp3", link = link, dateAdded = 1,
        format = YouTubeFormat.Audio(AudioCodec.MP3, 192), duration = 12.5,
    )

    test("is saved and read back with its format") {
        val json = Json {
            serializersModule = SerializersModule {
                polymorphic(IDownloadItem::class) { subclass(YouTubeDownloadItem::class) }
                polymorphic(IDownloadCredentials::class) { subclass(YouTubeDownloadCredentials::class) }
            }
        }
        val text = json.encodeToString<IDownloadItem>(item)
        text shouldContain "\"youtube\""
        json.decodeFromString<IDownloadItem>(text) shouldBe item
        val credentials = YouTubeDownloadCredentials.from(item)
        json.decodeFromString<IDownloadCredentials>(json.encodeToString<IDownloadCredentials>(credentials)) shouldBe credentials
    }

    test("a copy keeps its format") {
        val copy = item.copy(id = Some(9L), name = Some("b.mp3"))
        copy shouldBe item.copy(id = 9, name = "b.mp3")
    }

    test("new credentials replace the link and the format") {
        val mkv = YouTubeFormat.Video(VideoContainer.MKV, 720)
        val updated = item.copy().withCredentials(YouTubeDownloadCredentials(link = "https://youtu.be/jNQXAC9IVRw", format = mkv))
        updated.link shouldBe "https://youtu.be/jNQXAC9IVRw"
        updated.format shouldBe mkv
    }

    test("only a link to a video is valid") {
        shouldNotThrowAny { item.validateItem() }
        listOf("", "https://www.youtube.com/@channel", "https://example.com/watch?v=aqz-KE-bpKQ").forEach {
            shouldThrow<YouTubeException> { YouTubeDownloadCredentials(link = it).validateCredentials() }
            shouldThrow<YouTubeException> { item.copy(link = it).validateItem() }.failure shouldBe YouTubeFailure.INVALID_LINK
        }
    }
})
