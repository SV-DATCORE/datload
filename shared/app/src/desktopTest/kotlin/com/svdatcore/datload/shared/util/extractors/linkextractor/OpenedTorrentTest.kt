package com.svdatcore.datload.shared.util.extractors.linkextractor

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File

private const val MAGNET = "magnet:?xt=urn:btih:dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c&dn=Film"

class OpenedTorrentTest : FunSpec({
    val file = File("my film.torrent").absoluteFile

    test("a click on a magnet link opens it") {
        OpenedTorrent.linkOf(MAGNET) shouldBe MAGNET
        OpenedTorrent.linkOf("https://example.org/a.torrent") shouldBe "https://example.org/a.torrent"
    }

    test("a double click on a file gives its path") {
        OpenedTorrent.linkOf(file.path) shouldBe file.path
        // Linux gives an address
        OpenedTorrent.linkOf(file.toURI().toString()) shouldBe file.path
    }

    test("the running app does not work in the folder of the command line") {
        OpenedTorrent.linkOf(file.name) shouldBe file.path
    }

    test("everything else is left to the app") {
        listOf(
            "--background", "datload://add?data=1", "magnet:?xt=urn:btih:12", "https://example.org", "",
            "datload://add/x.torrent", "magnet:?dn=x.torrent", "ftp://example.org/x.torrent",
        ).forEach {
            OpenedTorrent.linkOf(it) shouldBe null
        }
    }
})
