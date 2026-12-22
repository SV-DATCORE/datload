package com.svdatcore.datload.shared.torrent.di

import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.datload.shared.repository.BaseAppRepository
import com.svdatcore.datload.shared.torrent.download.TorrentDownloader
import com.svdatcore.datload.shared.torrent.download.TorrentWorkFolder
import com.svdatcore.datload.shared.torrent.engine.TorrentEngine
import com.svdatcore.datload.shared.torrent.engine.TorrentNetwork
import com.svdatcore.datload.shared.torrent.engine.TorrentProxy
import com.svdatcore.datload.shared.torrent.engine.libtorrent.LibtorrentEngine
import com.svdatcore.datload.shared.torrent.metadata.TorrentFileClient
import com.svdatcore.datload.shared.torrent.metadata.TorrentSource
import com.svdatcore.datload.shared.torrent.ui.TorrentDownloaderInUi
import com.svdatcore.datload.shared.util.AppVersion
import com.svdatcore.datload.shared.util.DefinedPaths
import com.svdatcore.datload.shared.util.SharedConstants
import com.svdatcore.datload.shared.util.proxy.ProxyManager
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import org.koin.dsl.module

internal const val ENGINE_FOLDER_PROPERTY = "jlibtorrent.cache.dir"

/**
 * The repository needs the list of the downloaders: it is only asked for once a torrent starts.
 */
val torrentModule = module {
    single { TorrentProxy(get(), get(), get()) }
    single<TorrentEngine> {
        val repository by inject<BaseAppRepository>()
        val proxy by inject<TorrentProxy>()
        val proxyManager by inject<ProxyManager>()
        // the system only loads a library from an absolute path
        val folder = get<DefinedPaths>().systemDir.resolve("torrent").toFile().absoluteFile
        // the engine copies its library out of the app before it uses it, in the user's own folder by default
        System.setProperty(ENGINE_FOLDER_PROPERTY, folder.path)
        LibtorrentEngine(
            network = TorrentNetwork(
                clientName = "${SharedConstants.appDisplayName}/${AppVersion.get()}",
                downloadLimit = flow { emitAll(repository.appliedSpeedLimit) },
                proxy = { proxy.current() },
                proxyChanges = flow { emitAll(proxyManager.proxyData.map { }) },
            ),
            scope = get(),
            folder = folder,
        )
    }
    single { TorrentSource(engine = get(), website = TorrentFileClient(inject())) }
    single { TorrentDownloader(engine = get<TorrentEngine>(), source = get()) }
    single {
        val downloadManager by inject<DownloadManager>()
        TorrentDownloaderInUi(
            downloader = get(),
            source = get(),
            sizeAndSpeedUnitProvider = get(),
            savedMetadata = { id ->
                TorrentWorkFolder.of(downloadManager, id).takeIf { it.hasContent }?.readMetadata()
            },
        )
    }
}
