package com.svdatcore.datload.android.repository

import com.svdatcore.datload.android.pages.browser.BrowserActivity
import com.svdatcore.datload.android.storage.AppSettingsStorage
import com.svdatcore.datload.shared.IApplicationBackgroundTracker
import com.svdatcore.datload.shared.repository.BaseAppRepository
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.autoremove.RemovedDownloadsFromDiskTracker
import com.svdatcore.datload.shared.util.category.CategoryManager
import com.svdatcore.datload.shared.util.proxy.ProxyManager
import com.svdatcore.datload.shared.util.systemusage.SystemUsageMonitor
import com.svdatcore.core.downloader.DownloadSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

class AppRepository(
    scope: CoroutineScope,
    appSettings: AppSettingsStorage,
    proxyManager: ProxyManager,
    downloadSystem: DownloadSystem,
    downloadSettings: DownloadSettings,
    removedDownloadsFromDiskTracker: RemovedDownloadsFromDiskTracker,
    categoryManager: CategoryManager,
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
        appSettings.browserIconInLauncher
            .debounce(500)
            .distinctUntilChanged()
            .onEach { enabled ->
                BrowserActivity.Companion.Launcher.setEnabled(enabled)
            }.launchIn(scope)
    }
}
