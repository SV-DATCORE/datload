package com.svdatcore.datload.shared.torrent.metadata

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import java.io.File
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

class TorrentPathsTest : FunSpec({
    test("a path never leaves the folder of the torrent") {
        val root = File("downloads/torrent").canonicalFile
        listOf(
            "../../evil.exe", "..\\..\\evil.exe", "/etc/passwd", "C:\\Windows\\evil.dll", "a/../../b", "a/ .. /b",
            "\\\\server\\share\\x", "./x", "a//b", "", "..", "...", "a/.. ./b", "\u0000/../x",
        ).forEach { path ->
            val safe = TorrentPaths.safePath(path)
            val file = root.resolve(safe).canonicalFile
            file.startsWith(root) shouldBe true
            (file != root) shouldBe true
            safe.split('/') shouldNotContain ".."
        }
    }

    test("keeps the normal names as they are") {
        listOf("Film (2024) [1080p]/Film été.mkv", "a/b/.nfo", "日本語/ファイル.txt", "a.tar.gz").forEach {
            TorrentPaths.safePath(it) shouldBe it
        }
    }

    test("changes the names the disk refuses") {
        TorrentPaths.safeName("What? A: title.mkv") shouldBe "What A title.mkv"
        TorrentPaths.safeName("name. . ") shouldBe "name"
        TorrentPaths.safeName("CON") shouldBe "CON_"
        TorrentPaths.safeName("nul.txt") shouldBe "nul_.txt"
        TorrentPaths.safeName("console.txt") shouldBe "console.txt"
        TorrentPaths.safeName(" ?? ") shouldBe "torrent"
        // written from right to left, it would look like "photo exe.jpg"
        TorrentPaths.safeName("photo\u202egpj.exe") shouldBe "photo gpj.exe"
    }

    test("shortens a name that is too long without losing its extension") {
        val name = TorrentPaths.safeName("é".repeat(300) + ".mkv")
        name.length shouldBeLessThanOrEqual 150
        name shouldEndWith "é.mkv"
        TorrentPaths.safeName("\uD83D\uDE00".repeat(200)).last().isHighSurrogate() shouldBe false
    }

    test("two files never get the same name") {
        TorrentPaths.distinct(listOf("a/x.txt", "A/X.TXT", "a/x_1.txt", "a/x.txt", "b")) shouldBe
                listOf("a/x.txt", "A/X_1.TXT", "a/x_1_1.txt", "a/x_2.txt", "b")
    }

    test("a torrent made of thousands of equal names does not block the app") {
        val (names, duration) = measureTimedValue { TorrentPaths.distinct(List(50_000) { "folder/a b.txt" }) }
        names.toSet().size shouldBe 50_000
        duration shouldBeLessThan 5.seconds
    }
})
