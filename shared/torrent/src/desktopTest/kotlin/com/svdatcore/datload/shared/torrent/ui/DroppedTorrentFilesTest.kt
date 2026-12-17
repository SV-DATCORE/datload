package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import com.svdatcore.datload.shared.downloaderinui.DownloaderInUiRegistry
import com.svdatcore.datload.shared.torrent.TestFolders
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadCredentials
import com.svdatcore.datload.shared.util.extractors.linkextractor.DownloadCredentialExtractor
import com.svdatcore.datload.shared.util.extractors.linkextractor.DownloadCredentialsFromFiles
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class DroppedTorrentFilesTest : FunSpec({
    val folders = TestFolders()
    afterSpec { folders.deleteAll() }
    val folder = folders.create()
    fun file(name: String, content: String = "") = folder.resolve(name).apply { writeText(content) }
    val extractor = DownloadCredentialsFromFiles(
        downloaders = DownloaderInUiRegistry().apply { add(TorrentUiBench().downloaderInUi) },
        texts = object : DownloadCredentialExtractor<String> {
            override fun extract(input: String): List<IDownloadCredentials> =
                input.lines().map { HttpDownloadCredentials(link = it) }
        },
    )

    test("each dropped .torrent file is a download") {
        val first = file("first.torrent")
        val second = file("SECOND.TORRENT")
        extractor.extract(listOf(first, file("notes.txt", "https://example.org/1"), second, first)) shouldBe
                listOf(TorrentDownloadCredentials(first.path), TorrentDownloadCredentials(second.path))
    }

    test("a text file is still a list of links") {
        extractor.extract(listOf(file("links.txt", "https://example.org/1\nhttps://example.org/2"))) shouldBe
                listOf(HttpDownloadCredentials("https://example.org/1"), HttpDownloadCredentials("https://example.org/2"))
    }

    test("the other files are ignored") {
        extractor.extract(listOf(folder, folder.resolve("missing.txt"))) shouldBe emptyList()
        extractor.extract(listOf(file("video.txt", "a".repeat(1024 * 1024 + 1)))) shouldBe emptyList()
    }
})
