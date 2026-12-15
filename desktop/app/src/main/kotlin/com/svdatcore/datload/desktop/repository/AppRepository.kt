package com.svdatcore.datload.desktop.repository

import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.core.downloader.DownloadSettings
import com.svdatcore.datload.integration.Integration
import com.svdatcore.datload.integration.IntegrationResult
import com.svdatcore.datload.integration.IntegrationSettings
import com.svdatcore.datload.shared.IApplicationBackgroundTracker
import com.svdatcore.datload.shared.repository.BaseAppRepository
import com.svdatcore.datload.shared.util.SharedConstants
import com.svdatcore.datload.shared.storage.appsettings.BaseAppSettingsStorage
import com.svdatcore.datload.shared.util.ApiKeyUtil
import com.svdatcore.datload.shared.util.autoremove.RemovedDownloadsFromDiskTracker
import com.svdatcore.datload.shared.util.category.CategoryManager
import com.svdatcore.datload.shared.util.proxy.ProxyManager
import com.svdatcore.datload.shared.util.systemusage.SystemUsageMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.*
import kotlin.time.Duration.Companion.milliseconds

class AppRepository(
    scope: CoroutineScope,
    appSettings: BaseAppSettingsStorage,
    proxyManager: ProxyManager,
    downloadSystem: DownloadSystem,
    downloadSettings: DownloadSettings,
    removedDownloadsFromDiskTracker: RemovedDownloadsFromDiskTracker,
    categoryManager: CategoryManager,
    private val integration: Integration,
    appUsageMonitor: SystemUsageMonitor,
    backgroundTracker: IApplicationBackgroundTracker,
) : BaseAppRepository(
    scope = scope,
    appSettings = appSettings,
    proxyManager = proxyManager,
    downloadSystem = downloadSystem,
    downloadSettings = downloadSettings,
    removedDownloadsFromDiskTracker = removedDownloadsFromDiskTracker,
    categoryManager = categoryManager,
    appUsageMonitor = appUsageMonitor,
    backgroundTracker = backgroundTracker,
) {
    init {
        combine(
            apiEnabled,
            apiPort,
            apiAuthEnabled,
            apiAuthKey,
        ) { apiEnabled, apiPort, apiAuthEnabled, apiAuthKey ->
            if (!apiEnabled) {
                return@combine null
            }
            IntegrationSettings(
                port = apiPort,
                apiKey = apiAuthKey
                    .takeIf { ApiKeyUtil.isValidKey(apiAuthKey) },
                apiKeyEnforced = apiAuthEnabled,
                extensionOrigins = SharedConstants.chromeExtensionOrigins,
            )
        }
            .debounce(500.milliseconds)
            .onEach {
                if (it != null) {
                    integration.enable(it)
                } else {
                    integration.disable()
                }
            }.launchIn(scope)
        integration.integrationStatus.onEach { result ->
            //if there is an error in connection disable integration
            if (result is IntegrationResult.Fail) {
                apiEnabled.update { false }
            }
        }.launchIn(scope)
    }
}
