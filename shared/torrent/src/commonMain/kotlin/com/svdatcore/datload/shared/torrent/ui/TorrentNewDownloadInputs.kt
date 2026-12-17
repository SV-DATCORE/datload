package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.downloader.downloaditem.DownloadJobExtraConfig
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.flow.combineStateFlows
import com.svdatcore.core.util.flow.mapTwoWayStateFlow
import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.LinkCheckerFactory
import com.svdatcore.datload.shared.downloaderinui.add.NewDownloadInputs
import com.svdatcore.datload.shared.downloaderinui.add.NewDownloadUiChecker
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadCredentials
import com.svdatcore.datload.shared.torrent.download.TorrentDownloadItem
import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadata
import com.svdatcore.datload.shared.ui.configurable.Configurable
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import com.svdatcore.datload.shared.util.perhostsettings.PerHostSettingsItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class TorrentNewDownloadUiChecker(
    initialCredentials: TorrentDownloadCredentials,
    linkCheckerFactory: LinkCheckerFactory<TorrentDownloadCredentials, TorrentResponseInfo, DownloadSize.Bytes, TorrentLinkChecker>,
    initialFolder: String,
    initialName: String,
    downloadSystem: DownloadSystem,
    scope: CoroutineScope,
) : NewDownloadUiChecker<TorrentDownloadCredentials, TorrentResponseInfo, DownloadSize.Bytes, TorrentLinkChecker>(
    initialCredentials = initialCredentials,
    linkCheckerFactory = linkCheckerFactory,
    initialFolder = initialFolder,
    initialName = initialName,
    downloadSystem = downloadSystem,
    scope = scope,
) {
    val metadata: StateFlow<TorrentMetadata?> = linkChecker.metadata
}

class TorrentNewDownloadInputs(
    uiChecker: TorrentNewDownloadUiChecker,
    private val sizeAndSpeedUnitProvider: SizeAndSpeedUnitProvider,
) : NewDownloadInputs<
        TorrentDownloadItem,
        TorrentDownloadCredentials,
        TorrentResponseInfo,
        DownloadSize.Bytes,
        TorrentLinkChecker,
        >(uiChecker) {
    private val speedLimit = MutableStateFlow(0L)

    val files = TorrentFileSelection(
        metadata = uiChecker.metadata,
        selection = credentials.mapTwoWayStateFlow(
            map = { it.selectedFiles },
            unMap = { copy(selectedFiles = it) },
        ),
    )

    /**
     * the people who have the torrent of a magnet link are asked what it contains
     */
    val isSearching: StateFlow<Boolean> = combineStateFlows(
        credentials,
        uiChecker.metadata,
        uiChecker.gettingResponseInfo,
    ) { credentials, metadata, isLoading ->
        isLoading && metadata == null && TorrentLink.parse(credentials.link) is TorrentLink.Magnet
    }

    override val downloadItem: StateFlow<TorrentDownloadItem> = combineStateFlows(
        credentials,
        folder,
        name,
        downloadSize,
        speedLimit,
    ) { credentials, folder, name, size, speedLimit ->
        TorrentDownloadItem(
            id = -1,
            folder = folder,
            name = name,
            link = credentials.link,
            contentLength = size?.bytes ?: IDownloadItem.LENGTH_UNKNOWN,
            downloadPage = credentials.downloadPage,
            dateAdded = openedTime,
            speedLimit = speedLimit,
            headers = credentials.headers,
            selectedFiles = credentials.selectedFiles,
        )
    }

    override val downloadJobConfig: StateFlow<DownloadJobExtraConfig?> = MutableStateFlow(null)

    override val configurableList: List<Configurable<*>> = listOf(
        TorrentConfigurables.speedLimit(speedLimit, sizeAndSpeedUnitProvider),
        TorrentConfigurables.downloadPage(
            credentials.mapTwoWayStateFlow(
                map = { it.downloadPage.orEmpty() },
                unMap = { copy(downloadPage = it.ifEmpty { null }) },
            )
        ),
    )

    /**
     * the user name, the password and the connection count of a host mean nothing for a torrent
     */
    override fun applyHostSettingsToExtraConfig(extraConfig: PerHostSettingsItem) {
        extraConfig.speedLimit?.let { speedLimit.value = it }
    }

    override fun downloadSizeToStringSource(downloadSize: DownloadSize.Bytes): StringSource {
        return downloadSize.asStringSource(sizeAndSpeedUnitProvider.sizeUnit.value)
    }
}
