package com.svdatcore.datload.shared.torrent.download

import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.datload.shared.torrent.HASH
import com.svdatcore.datload.shared.torrent.MAGNET
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic

class TorrentDownloadItemTest : FunSpec({
    val item = TorrentDownloadItem(
        id = 4, folder = "out", name = "Album", link = MAGNET, contentLength = 60, dateAdded = 1, startTime = 2,
        status = DownloadStatus.Paused, speedLimit = 1000, headers = mapOf("Cookie" to "a"), selectedFiles = listOf(0, 2),
    )
    val json = Json {
        serializersModule = SerializersModule {
            polymorphic(IDownloadItem::class) {
                subclass(TorrentDownloadItem::class, TorrentDownloadItem.serializer())
            }
            polymorphic(IDownloadCredentials::class) {
                subclass(TorrentDownloadCredentials::class, TorrentDownloadCredentials.serializer())
            }
        }
    }

    test("is the same after a restart of the app") {
        val serializer = PolymorphicSerializer(IDownloadItem::class)
        val text = json.encodeToString(serializer, item)
        text shouldContain "\"type\":\"torrent\""
        json.decodeFromString(serializer, text) shouldBe item
    }

    test("the credentials survive the trip between two windows") {
        val serializer = PolymorphicSerializer(IDownloadCredentials::class)
        val credentials: IDownloadCredentials = TorrentDownloadCredentials.from(item)
        json.decodeFromString(serializer, json.encodeToString(serializer, credentials)) shouldBe credentials
        (credentials as TorrentDownloadCredentials).selectedFiles shouldBe listOf(0, 2)
    }

    test("a copy does not change the original") {
        val copy = item.copy()
        copy.name = "Other"
        copy.selectedFiles = null
        item.name shouldBe "Album"
        item.selectedFiles shouldBe listOf(0, 2)
    }

    test("the chosen files only mean something for the same torrent") {
        val credentials = TorrentDownloadCredentials.from(item)
        credentials.withLink("magnet:?xt=urn:btih:$HASH").selectedFiles shouldBe listOf(0, 2)
        credentials.withLink("https://example.org/other.torrent").selectedFiles shouldBe null
    }
})
