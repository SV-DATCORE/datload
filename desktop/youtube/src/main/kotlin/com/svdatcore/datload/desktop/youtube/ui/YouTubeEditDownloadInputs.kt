package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.downloader.downloaditem.DownloadJobExtraConfig
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.flow.mapTwoWayStateFlow
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadCredentials
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadItem
import com.svdatcore.datload.desktop.youtube.format.YouTubeFileName
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.shared.downloaderinui.CredentialAndItemMapper
import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.LinkCheckerFactory
import com.svdatcore.datload.shared.downloaderinui.edit.DownloadConflictDetector
import com.svdatcore.datload.shared.downloaderinui.edit.EditDownloadCheckerFactory
import com.svdatcore.datload.shared.downloaderinui.edit.EditDownloadInputs
import com.svdatcore.datload.shared.ui.configurable.Configurable
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * A link that comes from the browser carries the default format: the one of the download is kept,
 * it only changes with [YouTubeEditDownloadInputs.format].
 */
object YouTubeCredentialsMapper : CredentialAndItemMapper<YouTubeDownloadCredentials, YouTubeDownloadItem> {
    override fun itemToCredentials(item: YouTubeDownloadItem) = YouTubeDownloadCredentials.from(item)

    override fun appliedCredentialsToItem(
        item: YouTubeDownloadItem,
        credentials: YouTubeDownloadCredentials,
    ) = item.copy(link = credentials.link, downloadPage = credentials.downloadPage)

    override fun itemWithEditedName(item: YouTubeDownloadItem, name: String) = item.copy(name = name)

    override fun credentialsWithEditedLink(
        credentials: YouTubeDownloadCredentials,
        link: String,
    ) = credentials.copy(link = link)
}

class YouTubeEditDownloadInputs(
    currentDownloadItem: MutableStateFlow<YouTubeDownloadItem>,
    editedDownloadItem: MutableStateFlow<YouTubeDownloadItem>,
    conflictDetector: DownloadConflictDetector,
    linkCheckerFactory: LinkCheckerFactory<YouTubeDownloadCredentials, YouTubeResponseInfo, DownloadSize.Bytes, YouTubeLinkChecker>,
    editDownloadCheckerFactory: EditDownloadCheckerFactory<YouTubeDownloadItem, YouTubeDownloadCredentials, YouTubeResponseInfo, DownloadSize.Bytes, YouTubeLinkChecker>,
    scope: CoroutineScope,
    private val sizeAndSpeedUnitProvider: SizeAndSpeedUnitProvider,
) : EditDownloadInputs<
        YouTubeDownloadItem,
        YouTubeDownloadCredentials,
        YouTubeResponseInfo,
        DownloadSize.Bytes,
        YouTubeLinkChecker,
        YouTubeCredentialsMapper,
        >(
    currentDownloadItem = currentDownloadItem,
    editedDownloadItem = editedDownloadItem,
    mapper = YouTubeCredentialsMapper,
    scope = scope,
    conflictDetector = conflictDetector,
    linkCheckerFactory = linkCheckerFactory,
    editDownloadCheckerFactory = editDownloadCheckerFactory,
) {
    val format: MutableStateFlow<YouTubeFormat> = editedDownloadItem.mapTwoWayStateFlow(
        map = { it.format },
        unMap = { copy(format = it, name = YouTubeFileName.switchFormat(name, format, it)) },
    )

    override val downloadJobConfig: StateFlow<DownloadJobExtraConfig?> = MutableStateFlow(null)

    override val configurableList: List<Configurable<*>> = YouTubeConfigurables.format(
        format = format,
        enabled = currentDownloadItem.value.status != DownloadStatus.Completed,
    ) + listOf(
        YouTubeConfigurables.speedLimit(
            editedDownloadItem.mapTwoWayStateFlow(map = { it.speedLimit }, unMap = { copy(speedLimit = it) }),
            sizeAndSpeedUnitProvider,
        ),
        YouTubeConfigurables.downloadPage(
            editedDownloadItem.mapTwoWayStateFlow(
                map = { it.downloadPage.orEmpty() },
                unMap = { copy(downloadPage = it.ifEmpty { null }) },
            )
        ),
    )

    /**
     * the progress and the status stay the ones of [item]: it may be downloading while it is edited
     */
    override fun applyEditedItemTo(item: YouTubeDownloadItem) {
        val edited = editedDownloadItem.value
        item.link = edited.link
        item.downloadPage = edited.downloadPage
        item.folder = edited.folder
        item.name = edited.name
        item.format = edited.format
        item.speedLimit = edited.speedLimit
        item.duration = linkChecker.video.value?.durationSeconds ?: edited.duration
    }

    override fun downloadSizeToStringSource(downloadSize: DownloadSize.Bytes): StringSource {
        return downloadSize.asStringSource(sizeAndSpeedUnitProvider.sizeUnit.value)
    }
}
