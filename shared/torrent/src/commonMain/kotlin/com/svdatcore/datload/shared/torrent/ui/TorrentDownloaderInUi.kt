package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.http.IHttpBasedDownloadCredentials
import com.svdatcore.core.downloader.monitor.ProcessingDownloadItemFactoryInputs
import com.svdatcore.core.downloader.monitor.ProcessingDownloadItemState
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.shared.downloaderinui.BasicDownloadItem
import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.DownloaderInUi
import com.svdatcore.datload.shared.downloaderinui.LinkCheckerFactory
import com.svdatcore.datload.shared.downloaderinui.edit.DownloadConflictDetector
import com.svdatcore.datload.shared.pages.adddownload.AddDownloadCredentialsInUiProps
import com.svdatcore.datload.shared.pages.adddownload.ImportOptions
import com.svdatcore.datload.shared.torrent.download.ITorrentCredentials
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadCredentials
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadItem
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadJob
import com.svdatcore.datload.shared.torrent.download.TorrentDownloader
import com.svdatcore.datload.shared.torrent.download.TorrentName
import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadata
import com.svdatcore.datload.shared.torrent.metadata.TorrentPaths
import com.svdatcore.datload.shared.torrent.metadata.TorrentSource
import com.svdatcore.datload.shared.util.AddDownloadIntegrationRequestInUi
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * @param savedMetadata what the download that has this id already knows about its torrent
 */
class TorrentDownloaderInUi(
    downloader: TorrentDownloader,
    private val source: TorrentSource,
    private val sizeAndSpeedUnitProvider: SizeAndSpeedUnitProvider,
    private val savedMetadata: (Long) -> TorrentMetadata?,
) : DownloaderInUi<
        TorrentDownloadCredentials,
        TorrentResponseInfo,
        DownloadSize.Bytes,
        TorrentLinkChecker,
        TorrentDownloadItem,
        TorrentNewDownloadInputs,
        TorrentEditDownloadInputs,
        TorrentCredentialsMapper,
        TorrentDownloadJob,
        TorrentDownloader,
        >(downloader) {
    override val name: StringSource = "Torrent".asStringSource()

    override fun acceptDownloadCredentials(item: IDownloadCredentials): Boolean = item is ITorrentCredentials

    override fun supportsThisLink(link: String): Boolean = TorrentLink.parse(link) != null

    override fun createMinimumCredentials(link: String) = TorrentDownloadCredentials(link = link.trim())

    /**
     * The torrents of a website are chosen by a stranger, and shared while they are downloaded: the window always
     * shows them, even when the user lets the browser add its downloads silently.
     */
    fun recognizeTorrents(received: AddDownloadIntegrationRequestInUi): AddDownloadIntegrationRequestInUi {
        val recognized = received.addDownloadCredentials.map(::recognizeTorrent)
        val hasTorrent = recognized.any { acceptDownloadCredentials(it.credentials) }
        return received.copy(
            addDownloadCredentials = recognized,
            options = if (hasTorrent) ImportOptions() else received.options,
        )
    }

    /**
     * The browser and the local API only know ordinary links. The name they give is the one of the .torrent file.
     *
     * They have no business with the files of this computer: those links are left as they are, nothing can open them.
     */
    fun recognizeTorrent(received: AddDownloadCredentialsInUiProps): AddDownloadCredentialsInUiProps {
        val credentials = received.credentials
        val link = TorrentLink.parse(credentials.link)
        val isOnline = link is TorrentLink.Magnet || link is TorrentLink.Web
        if (acceptDownloadCredentials(credentials) || !isOnline) return received
        return AddDownloadCredentialsInUiProps(
            credentials = createMinimumCredentials(credentials.link).copy(
                downloadPage = credentials.downloadPage,
                headers = (credentials as? IHttpBasedDownloadCredentials)?.headers,
            ),
        )
    }

    /**
     * @return the name to show until the real one is known, null when this is not a torrent
     */
    fun findName(credentials: IDownloadCredentials): String? {
        return (credentials as? ITorrentCredentials)?.let { TorrentName.placeholder(it.requireTorrentLink()) }
    }

    override fun createBareDownloadItem(
        credentials: TorrentDownloadCredentials,
        basicDownloadItem: BasicDownloadItem,
    ): TorrentDownloadItem {
        val requestedName = basicDownloadItem.name.trim()
        val isNameOfTorrentFile = requestedName.endsWith(".${TorrentLink.FILE_EXTENSION}", ignoreCase = true)
        return TorrentDownloadItem(
            id = -1,
            folder = basicDownloadItem.folder,
            name = if (requestedName.isEmpty() || isNameOfTorrentFile) {
                // replaced by the real name as soon as it is known
                TorrentName.placeholder(credentials.requireTorrentLink())
            } else {
                TorrentPaths.safeName(requestedName)
            },
            link = credentials.link,
            downloadPage = credentials.downloadPage,
            dateAdded = System.currentTimeMillis(),
            speedLimit = basicDownloadItem.speedLimit,
            headers = credentials.headers,
            selectedFiles = credentials.selectedFiles,
        )
    }

    override fun createProcessingDownloadItemState(
        props: ProcessingDownloadItemFactoryInputs<TorrentDownloadJob>,
    ): ProcessingDownloadItemState = TorrentProcessingState.create(props)

    override fun createLinkChecker(initialCredentials: TorrentDownloadCredentials): TorrentLinkChecker {
        return TorrentLinkChecker(initialCredentials, source)
    }

    override fun newDownloadUiChecker(
        initialCredentials: TorrentDownloadCredentials,
        initialFolder: String,
        initialName: String,
        downloadSystem: DownloadSystem,
        scope: CoroutineScope,
    ) = TorrentNewDownloadUiChecker(initialCredentials, this, initialFolder, initialName, downloadSystem, scope)

    override fun createNewDownloadInputs(
        initialCredentials: TorrentDownloadCredentials,
        initialFolder: String,
        initialName: String,
        downloadSystem: DownloadSystem,
        scope: CoroutineScope,
    ) = TorrentNewDownloadInputs(
        uiChecker = newDownloadUiChecker(initialCredentials, initialFolder, initialName, downloadSystem, scope),
        sizeAndSpeedUnitProvider = sizeAndSpeedUnitProvider,
    )

    override fun createEditDownloadChecker(
        currentDownloadItem: MutableStateFlow<TorrentDownloadItem>,
        editedDownloadItem: MutableStateFlow<TorrentDownloadItem>,
        linkChecker: TorrentLinkChecker,
        conflictDetector: DownloadConflictDetector,
        scope: CoroutineScope,
    ) = TorrentEditDownloadChecker(currentDownloadItem, editedDownloadItem, linkChecker, conflictDetector, scope)

    override fun createEditDownloadInputs(
        currentDownloadItem: MutableStateFlow<TorrentDownloadItem>,
        editedDownloadItem: MutableStateFlow<TorrentDownloadItem>,
        conflictDetector: DownloadConflictDetector,
        scope: CoroutineScope,
    ) = TorrentEditDownloadInputs(
        currentDownloadItem = currentDownloadItem,
        editedDownloadItem = editedDownloadItem,
        conflictDetector = conflictDetector,
        linkCheckerFactory = EditedLinkCheckerFactory(currentDownloadItem.value.id),
        editDownloadCheckerFactory = this,
        scope = scope,
        sizeAndSpeedUnitProvider = sizeAndSpeedUnitProvider,
    )

    /**
     * the content of a torrent that nobody shares any more is still in the folder of its download
     */
    private inner class EditedLinkCheckerFactory(private val id: Long) :
        LinkCheckerFactory<TorrentDownloadCredentials, TorrentResponseInfo, DownloadSize.Bytes, TorrentLinkChecker> {
        override fun createLinkChecker(initialCredentials: TorrentDownloadCredentials): TorrentLinkChecker {
            return TorrentLinkChecker(initialCredentials, source, savedMetadata = { savedMetadata(id) })
        }
    }
}
