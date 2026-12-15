package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.downloader.monitor.ProcessingDownloadItemFactoryInputs
import com.svdatcore.core.downloader.monitor.ProcessingDownloadItemState
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.download.IYouTubeCredentials
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadCredentials
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadItem
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadJob
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloader
import com.svdatcore.datload.desktop.youtube.format.FormatMemory
import com.svdatcore.datload.desktop.youtube.format.YouTubeFileName
import com.svdatcore.datload.desktop.youtube.link.YouTubeLink
import com.svdatcore.datload.desktop.youtube.ytdlp.YouTubeEngine
import com.svdatcore.datload.shared.downloaderinui.BasicDownloadItem
import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.DownloaderInUi
import com.svdatcore.datload.shared.downloaderinui.edit.DownloadConflictDetector
import com.svdatcore.datload.shared.pages.adddownload.AddDownloadCredentialsInUiProps
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

class YouTubeDownloaderInUi(
    downloader: YouTubeDownloader,
    private val engine: YouTubeEngine,
    private val formatMemory: MutableStateFlow<FormatMemory>,
    private val components: YouTubeComponents,
    private val sizeAndSpeedUnitProvider: SizeAndSpeedUnitProvider,
) : DownloaderInUi<
        YouTubeDownloadCredentials,
        YouTubeResponseInfo,
        DownloadSize.Bytes,
        YouTubeLinkChecker,
        YouTubeDownloadItem,
        YouTubeNewDownloadInputs,
        YouTubeEditDownloadInputs,
        YouTubeCredentialsMapper,
        YouTubeDownloadJob,
        YouTubeDownloader,
        >(downloader) {
    override val name: StringSource = "YouTube".asStringSource()

    override fun acceptDownloadCredentials(item: IDownloadCredentials): Boolean = item is IYouTubeCredentials

    override fun supportsThisLink(link: String): Boolean = YouTubeLink.parse(link) != null

    override fun createMinimumCredentials(link: String): YouTubeDownloadCredentials {
        return YouTubeDownloadCredentials(link = link, format = formatMemory.value.selected)
    }

    /**
     * The browser and the local API only know web links. The name that comes with the link of a video is the one of
     * the web page, and the headers are meant for that page: neither is kept.
     */
    fun recognizeVideo(received: AddDownloadCredentialsInUiProps): AddDownloadCredentialsInUiProps {
        val credentials = received.credentials
        if (acceptDownloadCredentials(credentials) || !supportsThisLink(credentials.link)) return received
        return AddDownloadCredentialsInUiProps(
            credentials = createMinimumCredentials(credentials.link).copy(downloadPage = credentials.downloadPage),
        )
    }

    /**
     * For a download that starts without any window: there, nobody sees the title before the file is named.
     * Null when YouTube doesn't answer soon enough, the download itself will tell what is wrong.
     */
    suspend fun findName(credentials: IDownloadCredentials): String? {
        if (credentials !is YouTubeDownloadCredentials) return null
        val link = YouTubeLink.parse(credentials.link) ?: return null
        return try {
            withTimeoutOrNull(NAME_TIMEOUT) { YouTubeFileName.create(engine.fetchInfo(link).title, credentials.format) }
        } catch (e: YouTubeException) {
            titleIsMissing(link, e)
        } catch (e: IOException) {
            titleIsMissing(link, e)
        }
    }

    override fun createBareDownloadItem(
        credentials: YouTubeDownloadCredentials,
        basicDownloadItem: BasicDownloadItem,
    ): YouTubeDownloadItem {
        val videoId = credentials.requireYouTubeLink().videoId
        return YouTubeDownloadItem(
            id = -1,
            folder = basicDownloadItem.folder,
            name = YouTubeFileName.ensureValid(basicDownloadItem.name, videoId, credentials.format),
            link = credentials.link,
            downloadPage = credentials.downloadPage,
            dateAdded = System.currentTimeMillis(),
            speedLimit = basicDownloadItem.speedLimit,
            format = credentials.format,
        )
    }

    override fun createProcessingDownloadItemState(
        props: ProcessingDownloadItemFactoryInputs<YouTubeDownloadJob>,
    ): ProcessingDownloadItemState = YouTubeProcessingState.create(props)

    override fun createLinkChecker(initialCredentials: YouTubeDownloadCredentials): YouTubeLinkChecker {
        return YouTubeLinkChecker(initialCredentials, engine)
    }

    override fun newDownloadUiChecker(
        initialCredentials: YouTubeDownloadCredentials,
        initialFolder: String,
        initialName: String,
        downloadSystem: DownloadSystem,
        scope: CoroutineScope,
    ) = YouTubeNewDownloadUiChecker(initialCredentials, this, initialFolder, initialName, downloadSystem, scope)

    override fun createNewDownloadInputs(
        initialCredentials: YouTubeDownloadCredentials,
        initialFolder: String,
        initialName: String,
        downloadSystem: DownloadSystem,
        scope: CoroutineScope,
    ) = YouTubeNewDownloadInputs(
        uiChecker = newDownloadUiChecker(initialCredentials, initialFolder, initialName, downloadSystem, scope),
        formatMemory = formatMemory,
        components = components,
        sizeAndSpeedUnitProvider = sizeAndSpeedUnitProvider,
        scope = scope,
    )

    override fun createEditDownloadChecker(
        currentDownloadItem: MutableStateFlow<YouTubeDownloadItem>,
        editedDownloadItem: MutableStateFlow<YouTubeDownloadItem>,
        linkChecker: YouTubeLinkChecker,
        conflictDetector: DownloadConflictDetector,
        scope: CoroutineScope,
    ) = YouTubeEditDownloadChecker(currentDownloadItem, editedDownloadItem, linkChecker, conflictDetector, scope)

    override fun createEditDownloadInputs(
        currentDownloadItem: MutableStateFlow<YouTubeDownloadItem>,
        editedDownloadItem: MutableStateFlow<YouTubeDownloadItem>,
        conflictDetector: DownloadConflictDetector,
        scope: CoroutineScope,
    ) = YouTubeEditDownloadInputs(
        currentDownloadItem = currentDownloadItem,
        editedDownloadItem = editedDownloadItem,
        conflictDetector = conflictDetector,
        linkCheckerFactory = this,
        editDownloadCheckerFactory = this,
        scope = scope,
        sizeAndSpeedUnitProvider = sizeAndSpeedUnitProvider,
    )

    private companion object {
        val NAME_TIMEOUT = 20.seconds

        fun titleIsMissing(link: YouTubeLink, reason: Exception): String? {
            println("the title of the YouTube video ${link.videoId} is not available: ${reason.message}")
            return null
        }
    }
}
