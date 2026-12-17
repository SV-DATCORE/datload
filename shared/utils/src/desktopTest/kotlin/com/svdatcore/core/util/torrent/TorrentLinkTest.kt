package com.svdatcore.core.util.torrent

import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File

private const val HASH = "dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c"

class TorrentLinkTest : FunSpec({
    test("reads a magnet link and its name") {
        TorrentLink.parse("magnet:?xt=urn:btih:$HASH&dn=Big+Buck%20Bunny&tr=udp%3A%2F%2Ftracker.example%3A80") shouldBe
                TorrentLink.Magnet(
                    uri = "magnet:?xt=urn:btih:$HASH&dn=Big+Buck%20Bunny&tr=udp%3A%2F%2Ftracker.example%3A80",
                    infoHash = HASH,
                    displayName = "Big Buck Bunny",
                )
    }

    test("the hash may be in capitals, escaped, in base 32 or the longer one of the new torrents") {
        val sha256 = "ab".repeat(32)
        listOf(
            "MAGNET:?xt=urn:btih:${HASH.uppercase()}" to HASH,
            "magnet:?dn=x&xt=urn%3Abtih%3A$HASH" to HASH,
            "magnet:?xt.1=urn:btih:$HASH" to HASH,
            "magnet:?xt=urn:btih:3WBFL3G4PSSV7MF37AJSHWDQMLNR63I4" to HASH,
            "magnet:?xt=urn:btmh:1220$sha256" to sha256.take(40),
            // the engine names the torrents that have both hashes after the new one
            "magnet:?xt=urn:btih:$HASH&xt=urn:btmh:1220$sha256" to sha256.take(40),
        ).forEach { (link, hash) ->
            TorrentLink.parse(link).shouldBeInstanceOf<TorrentLink.Magnet>().infoHash shouldBe hash
        }
    }

    test("refuses a magnet link that does not lead to a torrent") {
        listOf(
            "magnet:",
            "magnet:?dn=only+a+name",
            "magnet:?xt=urn:btih:",
            "magnet:?xt=urn:btih:1234",
            "magnet:?xt=urn:btih:${"z".repeat(40)}",
            "magnet:?xt=urn:ed2k:$HASH",
            "magnet:?xt=urn:btih:$HASH\nmagnet:?xt=urn:btih:$HASH",
            "magnet:?xt=urn:btih:$HASH&dn=${"a".repeat(70_000)}",
        ).forEach { link -> withClue(link.take(80)) { TorrentLink.parse(link) shouldBe null } }
    }

    test("recognizes a .torrent file on a website") {
        listOf(
            "https://example.com/files/ubuntu.iso.torrent",
            "HTTP://example.com/a.TORRENT?key=1#top",
        ).forEach { TorrentLink.parse(it) shouldBe TorrentLink.Web(it) }
    }

    test("leaves the other links to the other downloaders") {
        listOf(
            "",
            "https://example.com/video.mp4",
            "https://example.com/?file=a.torrent",
            "https://example.com/#a.torrent",
            "https://example.torrent",
            "https://example.torrent/",
            "ftp://example.com/a.torrent",
            "a.torrent",
            "relative/a.torrent",
        ).forEach { link -> withClue(link) { TorrentLink.parse(link) shouldBe null } }
    }

    test("recognizes a .torrent file of the disk") {
        val file = File("some folder/ubuntu é.torrent").absoluteFile
        TorrentLink.parse(file.path) shouldBe TorrentLink.LocalFile(file)
        TorrentLink.parse(" ${file.path} ") shouldBe TorrentLink.LocalFile(file)
        TorrentLink.parse(file.toURI().toString()) shouldBe TorrentLink.LocalFile(file)
        TorrentLink.parse(File("video.mp4").absolutePath) shouldBe null
        if (Platform.isWindows()) {
            TorrentLink.parse("file:///C:/a b.torrent") shouldBe TorrentLink.LocalFile(File("C:/a b.torrent"))
        }
    }

    test("knows when the file is on another computer") {
        TorrentLink.LocalFile(File("a.torrent").absoluteFile).isOnNetwork shouldBe false
        if (Platform.isWindows()) {
            TorrentLink.LocalFile(File("""\\server\share\a.torrent""")).isOnNetwork shouldBe true
            TorrentLink.LocalFile(File("//server/share/a.torrent")).isOnNetwork shouldBe true
        }
    }

    test("two links may lead to the same torrent") {
        val link = "magnet:?xt=urn:btih:$HASH"
        TorrentLink.leadToSameTorrent(link, "magnet:?dn=x&xt=urn:btih:${HASH.uppercase()}&tr=http://a") shouldBe true
        TorrentLink.leadToSameTorrent(link, "magnet:?xt=urn:btih:${"a".repeat(40)}") shouldBe false
        TorrentLink.leadToSameTorrent(link, "https://example.com/a.torrent") shouldBe false
        TorrentLink.leadToSameTorrent("https://example.com/1", "https://example.com/2") shouldBe false
        TorrentLink.leadToSameTorrent("same", "same") shouldBe true
    }
})
