package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.downloader.downloaditem.DownloadJobExtraConfig
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.flow.combineStateFlows
import com.svdatcore.core.util.flow.mapTwoWayStateFlow
import com.svdatcore.core.util.flow.withPrevious
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadCredentials
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadItem
import com.svdatcore.datload.desktop.youtube.format.FormatMemory
import com.svdatcore.datload.desktop.youtube.format.YouTubeFileName
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormatOptions
import com.svdatcore.datload.desktop.youtube.metadata.YouTubeVideoInfo
import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.LinkCheckerFactory
import com.svdatcore.datload.shared.downloaderinui.add.NewDownloadInputs
import com.svdatcore.datload.shared.downloaderinui.add.NewDownloadUiChecker
import com.svdatcore.datload.shared.ui.configurable.Configurable
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import com.svdatcore.datload.shared.util.perhostsettings.PerHostSettingsItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

class YouTubeNewDownloadUiChecker(
    initialCredentials: YouTubeDownloadCredentials,
    linkCheckerFactory: LinkCheckerFactory<YouTubeDownloadCredentials, YouTubeResponseInfo, DownloadSize.Bytes, YouTubeLinkChecker>,
    initialFolder: String,
    initialName: String,
    downloadSystem: DownloadSystem,
    scope: CoroutineScope,
) : NewDownloadUiChecker<YouTubeDownloadCredentials, YouTubeResponseInfo, DownloadSize.Bytes, YouTubeLinkChecker>(
    initialCredentials = initialCredentials,
    linkCheckerFactory = linkCheckerFactory,
    initialFolder = initialFolder,
    initialName = initialName,
    downloadSystem = downloadSystem,
    scope = scope,
) {
    val video: StateFlow<YouTubeVideoInfo?> = linkChecker.video
    val formatOptions: StateFlow<YouTubeFormatOptions?> = linkChecker.formatOptions
}

class YouTubeNewDownloadInputs(
    uiChecker: YouTubeNewDownloadUiChecker,
    private val formatMemory: MutableStateFlow<FormatMemory>,
    val components: YouTubeComponents,
    private val sizeAndSpeedUnitProvider: SizeAndSpeedUnitProvider,
    scope: CoroutineScope,
) : NewDownloadInputs<
        YouTubeDownloadItem,
        YouTubeDownloadCredentials,
        YouTubeResponseInfo,
        DownloadSize.Bytes,
        YouTubeLinkChecker,
        >(uiChecker) {
    private val speedLimit = MutableStateFlow(0L)

    val format: MutableStateFlow<YouTubeFormat> = credentials.mapTwoWayStateFlow(
        map = { it.format },
        unMap = { copy(format = it) },
    )

    /**
     * what this video offers, null until YouTube answers
     */
    val formatOptions: StateFlow<YouTubeFormatOptions?> = uiChecker.formatOptions

    /**
     * the last video format and the last sound format, to go from one to the other
     */
    val lastFormats: FormatMemory get() = formatMemory.value

    override val downloadItem: StateFlow<YouTubeDownloadItem> = combineStateFlows(
        credentials,
        folder,
        name,
        uiChecker.video,
        speedLimit,
    ) { credentials, folder, name, video, speedLimit ->
        YouTubeDownloadItem(
            id = -1,
            folder = folder,
            name = name,
            link = credentials.link,
            downloadPage = credentials.downloadPage,
            dateAdded = openedTime,
            speedLimit = speedLimit,
            format = credentials.format,
            duration = video?.durationSeconds,
        )
    }

    override val downloadJobConfig: StateFlow<DownloadJobExtraConfig?> = MutableStateFlow(null)

    override val configurableList: List<Configurable<*>> = YouTubeConfigurables.format(format) + listOf(
        YouTubeConfigurables.speedLimit(speedLimit, sizeAndSpeedUnitProvider),
        YouTubeConfigurables.downloadPage(
            credentials.mapTwoWayStateFlow(
                map = { it.downloadPage.orEmpty() },
                unMap = { copy(downloadPage = it.ifEmpty { null }) },
            )
        ),
    )

    init {
        format
            .withPrevious()
            .onEach { (previous, current) -> if (previous != null) onFormatChanged(previous, current) }
            .launchIn(scope)
        components.installed
            .onEach { newDownloadUiChecker.refresh() }
            .launchIn(scope)
    }

    private fun onFormatChanged(previous: YouTubeFormat, current: YouTubeFormat) {
        name.update { YouTubeFileName.switchFormat(it, previous, current) }
        formatMemory.update { it.remember(current) }
    }

    /**
     * the user name, the password and the connection count of a host mean nothing for YouTube
     */
    override fun applyHostSettingsToExtraConfig(extraConfig: PerHostSettingsItem) {
        extraConfig.speedLimit?.let { speedLimit.value = it }
    }

    override fun downloadSizeToStringSource(downloadSize: DownloadSize.Bytes): StringSource {
        return downloadSize.asStringSource(sizeAndSpeedUnitProvider.sizeUnit.value)
    }
}
