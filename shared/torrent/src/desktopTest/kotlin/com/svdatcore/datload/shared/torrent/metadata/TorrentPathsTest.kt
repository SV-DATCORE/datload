package com.svdatcore.datload.shared.torrent.metadata

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.ints.shouldBeInRange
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

    test("shortens a name that is too long for Linux and Android, which count the bytes") {
        listOf("日", "Ж", "\uD83D\uDE00", "a日").forEach { letters ->
            val name = TorrentPaths.safeName(letters.repeat(150) + ".mkv")
            name.encodeToByteArray().size shouldBeInRange 230..240
            name shouldEndWith "$letters.mkv".takeLast(5)
        }
        // these ones are not too long
        "Ж".repeat(110).let { TorrentPaths.safeName(it) shouldBe it }
    }

    test("two files never get the same name") {
        TorrentPaths.distinct(listOf("a/x.txt", "A/X.TXT", "a/x_1.txt", "a/x.txt", "b")) shouldBe
                listOf("a/x.txt", "A/X_1.TXT", "a/x_1_1.txt", "a/x_2.txt", "b")
    }

    test("a file never gets the name of a folder, whichever comes first and whatever the case") {
        TorrentPaths.distinct(listOf("a", "a/b.txt")) shouldBe listOf("a_1", "a/b.txt")
        TorrentPaths.distinct(listOf("x/A/b/c.txt", "x/a", "x/a/B", "x/a_1/d", "x/a.txt", "x/a b")) shouldBe
                listOf("x/A/b/c.txt", "x/a_2", "x/a/B_1", "x/a_1/d", "x/a.txt", "x/a b")
    }

    test("a torrent made of thousands of files named like folders, or of a very deep one, does not block the app") {
        val paths = List(50_000) { "folder $it" } + List(50_000) { "folder $it/a" } + ("a/".repeat(500_000) + "a")
        val (names, duration) = measureTimedValue { TorrentPaths.distinct(paths) }
        names.take(50_000) shouldBe List(50_000) { "folder ${it}_1" }
        names.drop(50_000) shouldBe paths.drop(50_000)
        duration shouldBeLessThan 5.seconds
    }

    test("a torrent made of thousands of equal names does not block the app") {
        val (names, duration) = measureTimedValue { TorrentPaths.distinct(List(50_000) { "folder/a b.txt" }) }
        names.toSet().size shouldBe 50_000
        duration shouldBeLessThan 5.seconds
    }
})
