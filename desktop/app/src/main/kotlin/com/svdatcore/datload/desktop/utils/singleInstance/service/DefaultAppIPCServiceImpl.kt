package com.svdatcore.datload.desktop.utils.singleInstance.service

import com.svdatcore.datload.desktop.AppComponent
import com.svdatcore.datload.desktop.utils.singleInstance.SingleInstanceInitialized
import com.svdatcore.datload.integration.IntegrationHandler
import com.svdatcore.datload.integration.model.AddDownloadsFromIntegration
import com.svdatcore.datload.integration.model.ApiQueueModel
import com.svdatcore.datload.integration.model.NewDownloadTask
import com.svdatcore.core.downloader.downloaditem.contexts.RemovedBy
import com.svdatcore.core.downloader.downloaditem.contexts.User
import com.svdatcore.core.downloader.monitor.CompletedDownloadItemState
import com.svdatcore.core.downloader.monitor.ProcessingDownloadItemState
import com.svdatcore.core.downloader.monitor.statusOrFinished
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class DefaultAppIPCServiceImpl : IDefaultAppIPCService, KoinComponent {
    private suspend fun awaitAppBoot() {
        SingleInstanceInitialized.awaitDone()
    }

    private val appComponent: AppComponent by inject()
    private val downloadSystem get() = appComponent.downloadSystem
    private val integrationHandler: IntegrationHandler by inject()

    override suspend fun addDownloadByGui(request: AddDownloadsFromIntegration) {
        integrationHandler.addDownloadByGui(request)
    }

    override suspend fun addDownload(request: NewDownloadTask): Long {
        awaitAppBoot()
        return integrationHandler.addDownload(request)
    }

    override suspend fun pauseDownload(ids: List<Long>) {
        awaitAppBoot()
        for (id in ids) {
            downloadSystem.manualPause(id)
        }
    }

    override suspend fun resumeDownload(ids: List<Long>) {
        awaitAppBoot()
        for (id in ids) {
            downloadSystem.userManualResume(id)
        }
    }

    override suspend fun removeDownload(ids: List<Long>, alsoRemoveFile: Boolean) {
        awaitAppBoot()
        for (id in ids) {
            downloadSystem.removeDownload(id, alsoRemoveFile, RemovedBy(User))
        }
    }

    override suspend fun showDownload(ids: List<Long>): List<ShowDownloadIPC> {
        awaitAppBoot()

        val downloads = if (ids.isEmpty()) {
            downloadSystem.getDownloadItemsBy { true }.sortedBy { it.id }
        } else {
            ids.mapNotNull {
                runCatching {
                    downloadSystem.getDownloadItemById(it)
                }.getOrNull()
            }
        }
        return downloads.map {
            ShowDownloadIPC(
                name = it.name,
                folder = it.folder,
                id = it.id,
                status = ShowDownloadIPC.DownloadStatus.fromDownloadStatus(
                    it.status
                ),
                percent = null
            )
        }
    }

    override fun watchDownload(ids: List<Long>): Flow<List<ShowDownloadIPC>> {
        return flow {
            downloadSystem.downloadMonitor.downloadListFlow.collect { downloads ->
                val byId = downloads.associateBy { it.id }
                val toBeSend = ids
                    .ifEmpty { byId.keys.sorted() }
                    .mapNotNull(byId::get)
                    .map {
                        ShowDownloadIPC(
                            id = it.id,
                            name = it.name,
                            folder = it.folder,
                            status = ShowDownloadIPC.DownloadStatus.fromDownloadStatus(
                                it.statusOrFinished()
                            ),
                            percent = when (it) {
                                is ProcessingDownloadItemState -> it.percent
                                is CompletedDownloadItemState -> 100
                            }
                        )
                    }
                emit(toBeSend)
            }
        }
    }

    override suspend fun listQueues(): List<ApiQueueModel> {
        awaitAppBoot()
        return downloadSystem.queueManager.queues.value
            .asSequence()
            .map { it.queueModel.value }
            .map { ApiQueueModel(it.id, it.name) }
            .toList()
    }

}
