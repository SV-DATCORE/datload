package com.svdatcore.datload.desktop.integration

import com.svdatcore.datload.desktop.AppComponent
import com.svdatcore.datload.desktop.repository.AppRepository
import com.svdatcore.datload.desktop.youtube.ui.YouTubeDownloaderInUi
import com.svdatcore.datload.integration.IntegrationHandler
import com.svdatcore.datload.integration.model.*
import com.svdatcore.datload.shared.downloaderinui.BasicDownloadItem
import com.svdatcore.datload.shared.downloaderinui.DownloaderInUiRegistry
import com.svdatcore.datload.shared.pages.adddownload.AddDownloadCredentialsInUiProps
import com.svdatcore.datload.shared.torrent.metadata.TorrentPaths
import com.svdatcore.datload.shared.torrent.ui.TorrentDownloaderInUi
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.toAddDownloadCredentialsInUi
import com.svdatcore.datload.shared.util.toAddDownloadIntegrationRequestInUi
import com.svdatcore.core.downloader.NewDownloadItemProps
import com.svdatcore.core.downloader.downloaditem.EmptyContext
import com.svdatcore.core.downloader.queue.QueueManager
import com.svdatcore.core.downloader.utils.OnDuplicateStrategy
import com.svdatcore.core.util.DownloadLinkUtils
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.ConcurrentHashMap

private const val REQUEST_ID_TTL_MS = 5 * 60 * 1000L

/** The name of a download that nobody named: the decoded link can contain characters that the disk refuses. */
internal fun fileNameFromLink(link: String): String {
    return TorrentPaths.safeName(DownloadLinkUtils.extractNameFromLink(link) ?: link.substringAfterLast("/"))
}

class IntegrationHandlerImp : IntegrationHandler, KoinComponent {
    val appComponent by inject<AppComponent>()
    val downloadSystem by inject<DownloadSystem>()
    val queueManager by inject<QueueManager>()
    val appSettings by inject<AppRepository>()
    private val downloaderInUiRegistry by inject<DownloaderInUiRegistry>()
    private val youTube by inject<YouTubeDownloaderInUi>()
    private val torrents by inject<TorrentDownloaderInUi>()

    private val recentRequestIds = ConcurrentHashMap<String, Long>()

    // atomically records the id, returns true if it was already seen recently
    private fun isDuplicateRequest(requestId: String?): Boolean {
        if (requestId == null) return false
        val now = System.currentTimeMillis()
        recentRequestIds.values.removeIf { now - it > REQUEST_ID_TTL_MS }
        return recentRequestIds.putIfAbsent(requestId, now) != null
    }

    override suspend fun addDownloadByGui(
        request: AddDownloadsFromIntegration
    ) {
        if (isDuplicateRequest(request.requestId)) {
            return
        }
        val requestInUi = request.toAddDownloadIntegrationRequestInUi()
        appComponent.externalCredentialComingIntoApp(
            torrents.recognizeTorrents(
                requestInUi.copy(
                    addDownloadCredentials = requestInUi.addDownloadCredentials.map(youTube::recognizeVideo)
                )
            )
        )
    }

    /**
     * the browser and the local API only know ordinary links
     */
    private fun recognize(received: AddDownloadCredentialsInUiProps): AddDownloadCredentialsInUiProps {
        return torrents.recognizeTorrent(youTube.recognizeVideo(received))
    }

    override fun listQueues(): List<ApiQueueModel> {
        return queueManager.getAll().map { downloadQueue ->
            val queueModel = downloadQueue.getQueueModel()
            ApiQueueModel(id = queueModel.id, name = queueModel.name)
        }
    }

    override suspend fun addDownload(task: NewDownloadTask): Long {
        val addDownloaderInUiProps = recognize(task.downloadSource.toAddDownloadCredentialsInUi())
        val downloaderInUi = downloaderInUiRegistry.getDownloaderOf(
            addDownloaderInUiProps.credentials
        ) ?: error("Downloader for ${addDownloaderInUiProps.credentials::class.qualifiedName} not found")
        val downloadItem = downloaderInUi.createBareDownloadItem(
            addDownloaderInUiProps.credentials,
            basicDownloadItem = BasicDownloadItem(
                folder = task.folder ?: appSettings.saveLocation.value,
                name = task.name ?: addDownloaderInUiProps.extraConfig.suggestedName
                ?: youTube.findName(addDownloaderInUiProps.credentials)
                ?: torrents.findName(addDownloaderInUiProps.credentials)
                ?: fileNameFromLink(task.downloadSource.link),
            ),
        )
        val id = downloadSystem.addDownload(
            newDownload = NewDownloadItemProps(
                downloadItem = downloadItem,
                onDuplicateStrategy = OnDuplicateStrategy.default(),
                extraConfig = null,
                context = EmptyContext,
            ),
            queueId = task.queueId,
            categoryId = task.categoryId,
        )
        val queueId = task.queueId
        // either start the queue or manually start the download
        // both of them at the same time is not good idea
        if (task.startQueue && queueId != null) {
            val queue = queueManager.getQueue(queueId)
            queue.start()
        } else {
            if (task.startDownload) {
                downloadSystem.userManualResume(id)
            }
        }
        return id
    }

}
