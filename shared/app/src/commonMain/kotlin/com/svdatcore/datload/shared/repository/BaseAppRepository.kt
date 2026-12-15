package com.svdatcore.datload.shared.repository

import com.svdatcore.datload.shared.IApplicationBackgroundTracker
import com.svdatcore.datload.shared.storage.SpeedLimitMode.*
import com.svdatcore.datload.shared.storage.appsettings.BaseAppSettingsStorage
import com.svdatcore.datload.shared.storage.SupportedSizeUnits
import com.svdatcore.datload.shared.util.AutoStartManager
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.autoremove.RemovedDownloadsFromDiskTracker
import com.svdatcore.datload.shared.util.category.CategoryManager
import com.svdatcore.datload.shared.util.proxy.ProxyManager
import com.svdatcore.datload.shared.util.systemusage.SystemUsageMonitor
import com.svdatcore.core.downloader.DownloadManager
import com.svdatcore.core.downloader.DownloadSettings
import com.svdatcore.core.downloader.monitor.IDownloadMonitor
import com.svdatcore.core.util.datasize.ConvertSizeConfig
import com.svdatcore.core.util.flow.mapStateFlow
import com.svdatcore.core.util.flow.withPrevious
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlin.time.Duration.Companion.milliseconds

open class BaseAppRepository(
    protected val scope: CoroutineScope,
    protected val appSettings: BaseAppSettingsStorage,
    protected val proxyManager: ProxyManager,
    protected val downloadSystem: DownloadSystem,
    protected val downloadSettings: DownloadSettings,
    protected val removedDownloadsFromDiskTracker: RemovedDownloadsFromDiskTracker,
    protected val categoryManager: CategoryManager,
    private val appUsageMonitor: SystemUsageMonitor,
    private val backgroundTracker: IApplicationBackgroundTracker,
) : SizeAndSpeedUnitProvider {
    val theme = appSettings.theme
    val uiScale = appSettings.uiScale
    private val downloadManager: DownloadManager = downloadSystem.downloadManager
    private val downloadMonitor: IDownloadMonitor = downloadSystem.downloadMonitor

    val maxConcurrentDownloads = appSettings.maxConcurrentDownloads
    val speedLimitMode = appSettings.useSpeedLimit
    val speedLimiter = appSettings.speedLimit

    private val shouldUseSpeedLimit = speedLimitMode.flatMapLatest { mode ->
        when (mode) {
            Enabled -> flowOf(true)
            Disabled -> flowOf(false)
            EnabledWhenBessy -> combine(
                appUsageMonitor.isUserInteractingWithSystemFlow,
                backgroundTracker.isInBackgroundFlow
            ) { isUserInteracting, isInBackground ->
                isUserInteracting && isInBackground
            }
        }
    }.stateIn(scope, SharingStarted.Eagerly, false)

    /**
     * bytes per second for all the downloads together, 0 when there is no limit at the moment
     */
    val appliedSpeedLimit: Flow<Long> = combine(
        shouldUseSpeedLimit,
        speedLimiter,
    ) { useSpeedLimit, speedLimit ->
        if (useSpeedLimit) {
            speedLimit.coerceAtLeast(1)
        } else {
            0
        }
    }
    val isSpeedLimitApplied = MutableStateFlow(false)

    val threadCount = appSettings.threadCount
    val minPartSize = appSettings.minPartSize
    val dynamicPartCreation = appSettings.dynamicPartCreation
    val useServerLastModifiedTime = appSettings.useServerLastModifiedTime
    val appendExtensionToIncompleteDownloads = appSettings.appendExtensionToIncompleteDownloads
    val useSparseFileAllocation = appSettings.useSparseFileAllocation
    val maxDownloadRetryCount = appSettings.maxDownloadRetryCount
    val useAverageSpeed = appSettings.useAverageSpeed
    val saveLocation = appSettings.defaultDownloadFolder
    val apiEnabled = appSettings.apiEnabled
    val apiPort = appSettings.apiPort
    val apiAuthEnabled = appSettings.apiAuthEnabled
    val apiAuthKey = appSettings.apiAuthKey
    val trackDeletedFilesOnDisk = appSettings.trackDeletedFilesOnDisk

    override val sizeUnit = appSettings.sizeUnit.mapStateFlow {
        it.toConfig()
    }
    override val speedUnit = appSettings.speedUnit.mapStateFlow {
        it.toConfig()
    }


    fun setSizeUnit(sizeUnit: ConvertSizeConfig) {
        SupportedSizeUnits.fromConfig(sizeUnit)?.let {
            appSettings.sizeUnit.value = it
        }
    }

    fun setSpeedUnit(speedUnit: ConvertSizeConfig) {
        SupportedSizeUnits.fromConfig(speedUnit)?.let {
            appSettings.speedUnit.value = it
        }
    }

    fun boot() {
        updateDownloadSettings()
    }

    private fun updateDownloadSettings() {
        downloadSettings.defaultThreadCount = threadCount.value
        downloadSettings.dynamicPartCreationMode = dynamicPartCreation.value
        downloadSettings.useServerLastModifiedTime = useServerLastModifiedTime.value
        downloadSettings.appendExtensionToIncompleteDownloads = appendExtensionToIncompleteDownloads.value
        downloadSettings.useSparseFileAllocation = useSparseFileAllocation.value
        downloadSettings.maxDownloadRetryCount = maxDownloadRetryCount.value
        downloadSettings.globalSpeedLimit = speedLimiter.value
    }

    init {
        saveLocation
            .debounce(500.milliseconds)
            .withPrevious()
            .onEach { (oldDownloadFolder, newDownloadFolder) ->
                if (oldDownloadFolder == null) {
                    return@onEach
                }
                categoryManager.updateCategoryFoldersBasedOnDefaultDownloadFolder(
                    previousDownloadFolder = oldDownloadFolder,
                    currentDownloadFolder = newDownloadFolder,
                )
            }.launchIn(scope)
        //maybe its better to move this to another place
        appSettings.autoStartOnBoot
            .debounce(500.milliseconds)
            .onEach { enabled ->
                AutoStartManager.startOnBoot(enabled)
            }.launchIn(scope)
        appliedSpeedLimit
            .debounce(500.milliseconds)
            .onEach {
                isSpeedLimitApplied.value = it > 0L
                downloadSettings.globalSpeedLimit = it
                downloadManager.limitGlobalSpeed(it)
            }.launchIn(scope)
        useAverageSpeed
            .debounce(500.milliseconds)
            .onEach {
                downloadMonitor.useAverageSpeed = it
            }.launchIn(scope)
        threadCount
            .debounce(500.milliseconds)
            .onEach {
                downloadSettings.defaultThreadCount = it
                downloadManager.reloadSetting()
            }.launchIn(scope)
        minPartSize
            .debounce(500.milliseconds)
            .onEach {
                downloadSettings.minPartSize = it
                downloadManager.reloadSetting()
            }.launchIn(scope)
        dynamicPartCreation
            .debounce(500.milliseconds)
            .onEach {
                downloadSettings.dynamicPartCreationMode = it
                downloadManager.reloadSetting()
            }.launchIn(scope)
        useServerLastModifiedTime
            .debounce(500.milliseconds)
            .onEach {
                downloadSettings.useServerLastModifiedTime = it
                downloadManager.reloadSetting()
            }.launchIn(scope)
        appendExtensionToIncompleteDownloads
            .debounce(500.milliseconds)
            .onEach {
                downloadSettings.appendExtensionToIncompleteDownloads = it
                downloadManager.reloadSetting()
            }.launchIn(scope)
        useSparseFileAllocation
            .debounce(500.milliseconds)
            .onEach {
                downloadSettings.useSparseFileAllocation = it
                downloadManager.reloadSetting()
            }.launchIn(scope)
        maxDownloadRetryCount
            .debounce(500.milliseconds)
            .onEach {
                downloadSettings.maxDownloadRetryCount = it
                downloadManager.reloadSetting()
            }.launchIn(scope)
        trackDeletedFilesOnDisk
            .debounce(500.milliseconds)
            .onEach { enabled ->
                if (enabled) {
                    removedDownloadsFromDiskTracker.removeDownloadsThatFilesAreMissing()
                    removedDownloadsFromDiskTracker.start()
                } else {
                    removedDownloadsFromDiskTracker.stop()
                }
            }.launchIn(scope)
        maxConcurrentDownloads
            .debounce(500.milliseconds)
            .onEach {
                downloadSystem.manualDownloadQueue.setMaxConcurrent(it)
            }.launchIn(scope)
    }
}
