package com.svdatcore.datload.shared.pages.home

import com.svdatcore.core.downloader.monitor.CompletedDownloadItemState
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe

private data class KindCase(val name: String, val link: String, val expected: DownloadKind)

class DownloadKindTest : FunSpec({
    context("the kind comes from the link first, then from the file extension") {
        withData(
            KindCase("clip.mp4", "https://www.youtube.com/watch?v=abc", DownloadKind.YouTube),
            KindCase("clip.mp4", "https://YOUTU.BE/abc", DownloadKind.YouTube),
            KindCase("film.mkv", "magnet:?xt=urn:btih:${"a".repeat(40)}&tr=https://youtu.be", DownloadKind.Torrent),
            KindCase("film.mkv", "https://site.example/film.torrent", DownloadKind.Torrent),
            KindCase("film.mkv", "https://site.example/film.mkv", DownloadKind.Video),
            KindCase("FILM.MP4", "https://site.example/film", DownloadKind.Video),
            KindCase("song.flac", "https://site.example/song", DownloadKind.Audio),
            KindCase("photo.webp", "https://site.example/photo", DownloadKind.Image),
            KindCase("backup.tar.gz", "https://site.example/backup", DownloadKind.Archive),
            KindCase("setup.apk", "https://site.example/setup", DownloadKind.Application),
            KindCase("report.pdf", "https://site.example/report", DownloadKind.Document),
            KindCase("data.unknownext", "https://site.example/data", DownloadKind.Other),
            KindCase("no-extension", "https://site.example/zip", DownloadKind.Other),
            KindCase("", "https://site.example/", DownloadKind.Other),
        ) { (name, link, expected) ->
            DownloadKind.of(finishedDownload(name, link)) shouldBe expected
        }
    }
})

private fun finishedDownload(name: String, link: String) = CompletedDownloadItemState(
    id = 1,
    folder = "/downloads",
    name = name,
    downloadLink = link,
    contentLength = 10,
    saveLocation = name,
    dateAdded = 0,
    startTime = 0,
    completeTime = 0,
)
