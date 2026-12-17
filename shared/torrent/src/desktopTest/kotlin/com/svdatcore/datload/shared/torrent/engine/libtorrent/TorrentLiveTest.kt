package com.svdatcore.datload.shared.torrent.engine.libtorrent

import com.svdatcore.datload.shared.torrent.TestFolders
import com.svdatcore.datload.shared.torrent.engine.TorrentNetwork
import com.svdatcore.datload.shared.torrent.engine.TorrentTransfer
import com.svdatcore.datload.shared.torrent.relativeFiles
import com.svdatcore.datload.shared.torrent.metadata.Torrent
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.net.URI
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withTimeout

/**
 * "Sintel", a film of the Blender Foundation published under Creative Commons.
 *
 * The first tracker answers over HTTP: some networks only let the web through.
 */
private const val MAGNET = "magnet:?xt=urn:btih:08ada5a7a6183aae1e09d831df6748d566095a10&dn=Sintel" +
        "&tr=http%3A%2F%2Ftracker.opentrackr.org%3A1337%2Fannounce&tr=udp%3A%2F%2Fexplodie.org%3A6969"
private const val TORRENT_FILE = "https://webtorrent.io/torrents/sintel.torrent"

/**
 * Needs internet, so it only runs when it is asked for: `gradlew :shared:torrent:desktopTest -Ddatload.torrent.live=true`
 */
class TorrentLiveTest : FunSpec({
    val enabled = System.getProperty("datload.torrent.live") == "true"
    val folders = TestFolders()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val engine = LibtorrentEngine(
        network = TorrentNetwork(clientName = "Datload test"),
        scope = scope,
        folder = folders.create(),
    )

    suspend fun downloadSubtitles(torrent: Torrent, magnet: String?) {
        println("live: ${torrent.metadata.name}, ${torrent.metadata.files.map { "${it.path} ${it.size}" }}")
        val chosen = torrent.metadata.files.filter { it.path.endsWith(".srt") }
        val output = folders.create().resolve("Sintel")
        val transfer = TorrentTransfer(
            torrent, output, magnet, chosen.map { it.index }, folders.create().resolve("resume"), MutableStateFlow(0),
        )
        val last = withTimeout(4.minutes) {
            engine.download(transfer).onEach { println("live: $it") }.last()
        }
        last.receivedBytes shouldBe last.wantedBytes
        last.wantedBytes shouldBeLessThan torrent.metadata.sizeOf(null)
        output.relativeFiles() shouldBe chosen.map { it.path }.sorted()
        chosen.forEach { output.resolve(it.path).length() shouldBe it.size }
        output.resolve("Sintel.en.srt").readText() shouldContain "-->"
    }

    afterSpec {
        scope.cancel()
        folders.deleteAll()
    }

    test("downloads the subtitles of a public film from a magnet link").config(enabled = enabled, timeout = 8.minutes) {
        downloadSubtitles(engine.fetch(MAGNET), MAGNET)
    }

    test("downloads them from a .torrent file").config(enabled = enabled, timeout = 8.minutes) {
        val torrent = engine.read(URI(TORRENT_FILE).toURL().readBytes())
        downloadSubtitles(torrent, magnet = null)
    }
})
