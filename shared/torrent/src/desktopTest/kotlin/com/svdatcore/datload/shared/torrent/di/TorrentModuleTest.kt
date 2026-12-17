package com.svdatcore.datload.shared.torrent.di

import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.datload.shared.torrent.download.TorrentDownloader
import com.svdatcore.datload.shared.util.DefinedPaths
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import okio.Path.Companion.toOkioPath
import org.koin.dsl.koinApplication
import org.koin.dsl.module

class TorrentModuleTest : FunSpec({
    // the other tests use the engine too
    afterSpec { System.clearProperty(ENGINE_FOLDER_PROPERTY) }

    test("the downloader does not wait for the settings, which are read with the list of the downloaders") {
        val app = koinApplication {
            modules(
                torrentModule,
                module {
                    single<CoroutineScope> { CoroutineScope(Dispatchers.Default) }
                    single<DefinedPaths> { object : DefinedPaths(File("build/unused").toOkioPath()) {} }
                    // what the real one does through its proxy, its settings and the JSON format
                    single<HttpDownloaderClient> {
                        get<TorrentDownloader>()
                        mockk()
                    }
                },
            )
        }
        val downloader = app.koin.get<TorrentDownloader>()
        app.koin.get<HttpDownloaderClient>()
        app.koin.get<TorrentDownloader>() shouldBeSameInstanceAs downloader
        // the system refuses to load the engine otherwise
        File(System.getProperty(ENGINE_FOLDER_PROPERTY)).isAbsolute shouldBe true
    }
})
