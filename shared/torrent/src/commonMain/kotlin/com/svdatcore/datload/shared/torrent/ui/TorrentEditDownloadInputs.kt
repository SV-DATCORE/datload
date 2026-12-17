package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.downloader.downloaditem.DownloadJobExtraConfig
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.flow.mapTwoWayStateFlow
import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.shared.downloaderinui.CredentialAndItemMapper
import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.LinkCheckerFactory
import com.svdatcore.datload.shared.downloaderinui.edit.DownloadConflictDetector
import com.svdatcore.datload.shared.downloaderinui.edit.EditDownloadCheckerFactory
import com.svdatcore.datload.shared.downloaderinui.edit.EditDownloadInputs
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadCredentials
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadItem
import com.svdatcore.datload.shared.ui.configurable.Configurable
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * A new link for the same torrent, with other trackers for example, does not say which files were chosen:
 * the download keeps its own choice.
 */
object TorrentCredentialsMapper : CredentialAndItemMapper<TorrentDownloadCredentials, TorrentDownloadItem> {
    override fun itemToCredentials(item: TorrentDownloadItem) = TorrentDownloadCredentials.from(item)

    override fun appliedCredentialsToItem(
        item: TorrentDownloadItem,
        credentials: TorrentDownloadCredentials,
    ): TorrentDownloadItem {
        val isSameTorrent = TorrentLink.leadToSameTorrent(item.link, credentials.link)
        return item.copy(
            link = credentials.link,
            downloadPage = credentials.downloadPage,
            headers = credentials.headers,
            selectedFiles = if (isSameTorrent) item.selectedFiles else credentials.selectedFiles,
        )
    }

    override fun itemWithEditedName(item: TorrentDownloadItem, name: String) = item.copy(name = name)

    override fun credentialsWithEditedLink(
        credentials: TorrentDownloadCredentials,
        link: String,
    ) = credentials.withLink(link)
}

class TorrentEditDownloadInputs(
    currentDownloadItem: MutableStateFlow<TorrentDownloadItem>,
    editedDownloadItem: MutableStateFlow<TorrentDownloadItem>,
    conflictDetector: DownloadConflictDetector,
    linkCheckerFactory: LinkCheckerFactory<TorrentDownloadCredentials, TorrentResponseInfo, DownloadSize.Bytes, TorrentLinkChecker>,
    editDownloadCheckerFactory: EditDownloadCheckerFactory<TorrentDownloadItem, TorrentDownloadCredentials, TorrentResponseInfo, DownloadSize.Bytes, TorrentLinkChecker>,
    scope: CoroutineScope,
    private val sizeAndSpeedUnitProvider: SizeAndSpeedUnitProvider,
) : EditDownloadInputs<
        TorrentDownloadItem,
        TorrentDownloadCredentials,
        TorrentResponseInfo,
        DownloadSize.Bytes,
        TorrentLinkChecker,
        TorrentCredentialsMapper,
        >(
    currentDownloadItem = currentDownloadItem,
    editedDownloadItem = editedDownloadItem,
    mapper = TorrentCredentialsMapper,
    scope = scope,
    conflictDetector = conflictDetector,
    linkCheckerFactory = linkCheckerFactory,
    editDownloadCheckerFactory = editDownloadCheckerFactory,
) {
    /**
     * null once everything is there: choosing other files would not download them
     */
    val files: TorrentFileSelection? = if (currentDownloadItem.value.status == DownloadStatus.Completed) null else {
        TorrentFileSelection(
            metadata = linkChecker.metadata,
            selection = editedDownloadItem.mapTwoWayStateFlow(
                map = { it.selectedFiles },
                unMap = { copy(selectedFiles = it) },
            ),
        )
    }

    override val downloadJobConfig: StateFlow<DownloadJobExtraConfig?> = MutableStateFlow(null)

    override val configurableList: List<Configurable<*>> = listOf(
        TorrentConfigurables.speedLimit(
            editedDownloadItem.mapTwoWayStateFlow(map = { it.speedLimit }, unMap = { copy(speedLimit = it) }),
            sizeAndSpeedUnitProvider,
        ),
        TorrentConfigurables.downloadPage(
            editedDownloadItem.mapTwoWayStateFlow(
                map = { it.downloadPage.orEmpty() },
                unMap = { copy(downloadPage = it.ifEmpty { null }) },
            )
        ),
    )

    /**
     * the progress and the status stay the ones of [item]: it may be downloading while it is edited
     */
    override fun applyEditedItemTo(item: TorrentDownloadItem) {
        val edited = editedDownloadItem.value
        item.link = edited.link
        item.downloadPage = edited.downloadPage
        item.headers = edited.headers
        item.folder = edited.folder
        item.name = edited.name
        item.selectedFiles = edited.selectedFiles
        item.speedLimit = edited.speedLimit
    }

    override fun downloadSizeToStringSource(downloadSize: DownloadSize.Bytes): StringSource {
        return downloadSize.asStringSource(sizeAndSpeedUnitProvider.sizeUnit.value)
    }
}
