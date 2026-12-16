package com.svdatcore.core.downloader.downloaditem.hls

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.downloader.DownloadSettings
import com.svdatcore.core.downloader.DownloaderRegistry
import com.svdatcore.core.downloader.NewDownloadItemProps
import com.svdatcore.core.downloader.db.MemoryDownloadListDB
import com.svdatcore.core.downloader.db.MemoryDownloadPartStatesDB
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.EmptyContext
import com.svdatcore.core.downloader.utils.EmptyFileCreator
import com.svdatcore.core.downloader.utils.IDiskStat
import com.svdatcore.core.downloader.utils.OnDuplicateStrategy
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.cancel
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okio.Buffer
import java.io.File
import kotlin.time.Duration.Companion.seconds

private class FileServer(private val files: Map<String, String>) : Dispatcher() {
    override fun dispatch(request: RecordedRequest): MockResponse {
        val content = files[request.url.encodedPath] ?: return MockResponse.Builder().code(404).build()
        val range = request.headers["range"] ?: return MockResponse.Builder().body(content.toBody()).build()
        val (from, to) = range.removePrefix("bytes=").split("-").map { it.toInt() }
        return MockResponse.Builder().code(206)
            .setHeader("Content-Range", "bytes $from-$to/${content.length}")
            .body(content.substring(from, to + 1).toBody())
            .build()
    }

    private fun String.toBody() = Buffer().writeString(this, Charsets.ISO_8859_1)
}

class HLSDownloadJobTest : FunSpec({
    val folder = tempdir()

    suspend fun download(name: String, files: Map<String, String>): File {
        val server = MockWebServer().also {
            it.dispatcher = FileServer(files)
            it.start()
        }
        val manager = DownloadManager(
            dlListDb = MemoryDownloadListDB(),
            partListDb = MemoryDownloadPartStatesDB(),
            settings = DownloadSettings(),
            emptyFileCreator = EmptyFileCreator(
                object : IDiskStat {
                    override fun getRemainingSpace(path: File): Long = Long.MAX_VALUE
                },
                useSparseFile = { false },
            ),
            downloaderRegistry = DownloaderRegistry().apply { add(HLSDownloader(lazy { testClient })) },
            downloadDataFolder = folder.resolve("parts-$name"),
        )
        try {
            manager.boot()
            val id = manager.addDownload(
                NewDownloadItemProps(
                    downloadItem = HLSDownloadItem(
                        id = -1, folder = folder.path, name = name, dateAdded = 0,
                        link = server.url("/film/index.m3u8").toString(),
                    ),
                    extraConfig = null,
                    onDuplicateStrategy = OnDuplicateStrategy.Abort,
                    context = EmptyContext,
                )
            )
            manager.resume(id)
            eventually(10.seconds) {
                manager.getDownloadList().single().status shouldBe DownloadStatus.Completed
            }
        } finally {
            manager.scope.cancel()
            server.close()
        }
        return folder.resolve(name)
    }

    fun playlist(vararg lines: String) =
        (listOf("#EXTM3U", "#EXT-X-VERSION:7", "#EXT-X-TARGETDURATION:4") + lines + "#EXT-X-ENDLIST").joinToString("\n")

    test("the file of an fMP4 stream starts with its initialization segment") {
        val segments = (0..11).associate { "/film/part$it.m4s" to "<part $it>" }
        val lines = segments.keys.flatMap { listOf("#EXTINF:4,", it) }

        val file = download(
            "film.mp4",
            segments + mapOf(
                "/film/index.m3u8" to playlist("#EXT-X-MAP:URI=\"init.mp4\"", *lines.toTypedArray()),
                "/film/init.mp4" to "<init>",
            )
        )

        file.readText() shouldBe "<init>" + segments.values.joinToString("")
    }

    test("the file of an fMP4 stream says how long it lasts") {
        val file = download(
            "length.mp4",
            mapOf(
                "/film/index.m3u8" to
                        playlist("#EXT-X-MAP:URI=\"init.mp4\"", "#EXTINF:4,", "a.m4s", "#EXTINF:2.5,", "b.m4s"),
                "/film/init.mp4" to mp4(movieHeader(0), after = "").toString(Charsets.ISO_8859_1),
                "/film/a.m4s" to "<a>",
                "/film/b.m4s" to "<b>",
            )
        )

        file.readBytes() shouldBe mp4(movieHeader(6_500), after = "<a><b>")
    }

    test("a stream made of the pieces of a single file gives this file") {
        val file = download(
            "single.mp4",
            mapOf(
                "/film/all.mp4" to "<init><a><bb>",
                "/film/index.m3u8" to playlist(
                    "#EXT-X-MAP:URI=\"all.mp4\",BYTERANGE=\"6@0\"",
                    "#EXTINF:4,", "#EXT-X-BYTERANGE:3@6", "all.mp4",
                    "#EXTINF:4,", "#EXT-X-BYTERANGE:4", "all.mp4",
                ),
            )
        )

        file.readText() shouldBe "<init><a><bb>"
    }

    test(".ts streams are still joined") {
        val file = download(
            "film.ts",
            mapOf(
                "/film/index.m3u8" to playlist("#EXTINF:4,", "a.ts", "#EXTINF:4,", "b.ts"),
                "/film/a.ts" to "<a>",
                "/film/b.ts" to "<b>",
            )
        )

        file.readText() shouldBe "<a><b>"
    }
})
