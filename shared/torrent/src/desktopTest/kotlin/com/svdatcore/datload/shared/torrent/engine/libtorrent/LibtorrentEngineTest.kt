package com.svdatcore.datload.shared.torrent.engine.libtorrent

import com.svdatcore.datload.shared.torrent.TestFolders
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import com.svdatcore.datload.shared.torrent.engine.TorrentNetwork
import com.svdatcore.datload.shared.torrent.engine.TorrentTransfer
import com.svdatcore.datload.shared.torrent.metadata.Torrent
import com.svdatcore.datload.shared.torrent.relativeFiles
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.shouldBe
import java.io.File
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val MB = 1024 * 1024

/**
 * The real engine, with the two ends of the transfer on this computer.
 */
class LibtorrentEngineTest : FunSpec({
    val folders = TestFolders()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val engine = LibtorrentEngine(
        network = TorrentNetwork(clientName = "test", listenOn = "127.0.0.1:0", findsPeers = false),
        scope = scope,
        folder = folders.create(),
        fetchTimeout = 20.seconds,
        idleTime = 1.seconds,
    )

    fun createAlbum(): File = folders.create().resolve("Album été").also { album ->
        listOf("1.mp3" to 3 * MB, "covers/front.jpg" to 70_000, "covers/large/back.jpg" to 900_000, "empty.txt" to 0)
            .forEachIndexed { index, (path, size) ->
                album.resolve(path).apply { parentFile.mkdirs() }.writeBytes(Random(index).nextBytes(size))
            }
    }

    fun transferOf(
        torrent: Torrent,
        magnet: String?,
        output: File = folders.create().resolve("My album"),
        selection: List<Int>? = null,
        resumeFile: File = folders.create().resolve("resume"),
        speedLimit: MutableStateFlow<Long> = MutableStateFlow(0),
    ) = TorrentTransfer(torrent, output, magnet, selection, resumeFile, speedLimit)

    afterSpec {
        scope.cancel()
        folders.deleteAll()
    }

    test("finds the content of a magnet link and downloads it under the name the user wants") {
        val album = createAlbum()
        TestSeeder(album).use { seeder ->
            val torrent = engine.fetch(seeder.magnet)
            torrent.metadata.name shouldBe "Album été"
            torrent.metadata.isFolder shouldBe true
            torrent.metadata.files.map { it.path }.sorted() shouldBe album.relativeFiles()
            torrent.metadata.sizeOf(null) shouldBe 3 * MB + 970_000

            val transfer = transferOf(torrent, seeder.magnet)
            val last = withTimeout(60.seconds) { engine.download(transfer).toList() }.last()
            last.receivedBytes shouldBe last.wantedBytes
            transfer.output.relativeFiles() shouldBe album.relativeFiles()
            album.relativeFiles().forEach {
                transfer.output.resolve(it).readBytes() contentEquals album.resolve(it).readBytes() shouldBe true
            }
            // nothing is kept open
            transfer.output.deleteRecursively() shouldBe true
        }
    }

    test("a torrent with one file is written as this file") {
        val file = folders.create().resolve("ubuntu.iso").apply { writeBytes(Random(1).nextBytes(2 * MB)) }
        TestSeeder(file).use { seeder ->
            val torrent = engine.read(seeder.content)
            torrent.metadata.isFolder shouldBe false
            val transfer = transferOf(torrent, seeder.magnet, output = folders.create().resolve("renamed.iso"))
            withTimeout(60.seconds) { engine.download(transfer).last() }
            transfer.output.readBytes() contentEquals file.readBytes() shouldBe true
            transfer.output.parentFile.list()!!.toList() shouldBe listOf("renamed.iso")
        }
    }

    test("only downloads the chosen files") {
        TestSeeder(createAlbum()).use { seeder ->
            val torrent = engine.read(seeder.content)
            val chosen = torrent.metadata.files.filter { it.path.startsWith("covers/") }
            val transfer = transferOf(torrent, seeder.magnet, selection = chosen.map { it.index })
            withTimeout(60.seconds) { engine.download(transfer).last() }
            transfer.output.relativeFiles() shouldBe chosen.map { it.path }.sorted()
        }
    }

    test("continues after a pause, follows the speed limit, and refuses the same torrent twice") {
        val file = folders.create().resolve("film.mkv").apply { writeBytes(Random(2).nextBytes(8 * MB)) }
        TestSeeder(file).use { seeder ->
            val torrent = engine.read(seeder.content)
            val limit = MutableStateFlow(600_000L)
            val transfer = transferOf(
                torrent, seeder.magnet, output = folders.create().resolve("film.mkv"), speedLimit = limit,
            )
            var received = 0L
            val first = scope.launch {
                engine.download(transfer).collect { received = it.receivedBytes }
            }
            withTimeout(30.seconds) { while (received < MB) kotlinx.coroutines.delay(50) }
            shouldThrow<TorrentException> { engine.download(transfer).first() }
                .failure shouldBe TorrentFailure.ALREADY_DOWNLOADING
            first.cancel()
            first.join()
            received shouldBeLessThan 8L * MB
            transfer.resumeFile.length() shouldBeGreaterThan 0

            limit.value = 0
            val next = withTimeout(60.seconds) { engine.download(transfer).toList() }
            next.first { !it.isChecking }.receivedBytes shouldBeGreaterThan MB / 2L
            transfer.output.readBytes() contentEquals file.readBytes() shouldBe true
        }
    }

    test("checks the files when it does not know where it was") {
        val file = folders.create().resolve("film.mkv").apply { writeBytes(Random(3).nextBytes(4 * MB)) }
        TestSeeder(file).use { seeder ->
            val output = folders.create().resolve("film.mkv")
            output.writeBytes(file.readBytes().copyOf(3 * MB).copyOf(4 * MB))
            val transfer = transferOf(engine.read(seeder.content), seeder.magnet, output = output)
            transfer.resumeFile.writeText("not a resume file")
            val progress = withTimeout(60.seconds) { engine.download(transfer).toList() }
            progress.first { !it.isChecking }.receivedBytes shouldBeGreaterThan 2L * MB
            output.readBytes() contentEquals file.readBytes() shouldBe true
        }
    }

    test("says that nobody has the torrent") {
        val lonely = LibtorrentEngine(
            network = TorrentNetwork("test", flowOf(0), listenOn = "127.0.0.1:0", findsPeers = false),
            scope = scope, folder = folders.create(), fetchTimeout = 2.seconds, idleTime = 0.seconds,
        )
        shouldThrow<TorrentException> { lonely.fetch("magnet:?xt=urn:btih:${"a".repeat(40)}") }
            .failure shouldBe TorrentFailure.NO_PEERS
    }

    test("refuses what is not a torrent") {
        listOf("", "hello", "d4:infod4:name1:aee", "<html></html>").forEach { content ->
            shouldThrow<TorrentException> { engine.read(content.encodeToByteArray()) }
                .failure shouldBe TorrentFailure.INVALID_TORRENT
        }
        shouldThrow<TorrentException> { engine.fetch("magnet:?dn=nothing") }.failure shouldBe TorrentFailure.INVALID_LINK
    }

    test("never writes outside of the folder, whatever the torrent says") {
        val piece = "0".repeat(20)
        fun file(vararg path: String) =
            "d6:lengthi5e4:pathl${path.joinToString("") { "${it.length}:$it" }}ee"
        val files = file("..", "..", "evil.exe") + file("C:", "evil.dll") + file("a", "..", "CON")
        val content = "d4:infod5:filesl${files}e4:name5:../..12:piece lengthi16384e6:pieces20:${piece}ee"
        val metadata = engine.read(content.encodeToByteArray()).metadata
        val root = folders.create()
        metadata.name.contains('/') shouldBe false
        metadata.files.forEach { root.resolve(it.path).canonicalFile.startsWith(root) shouldBe true }
        metadata.files.map { it.path.substringAfterLast('/') } shouldContain "evil.exe"
    }
})
