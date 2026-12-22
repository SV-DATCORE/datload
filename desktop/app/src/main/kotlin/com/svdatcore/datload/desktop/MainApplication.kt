package com.svdatcore.datload.desktop

import com.svdatcore.core.util.AppVersionTracker
import com.svdatcore.datload.UpdateManager
import com.svdatcore.datload.automatic.AutomaticUpdater
import com.svdatcore.datload.desktop.browserextension.BrowserExtension
import com.svdatcore.datload.desktop.di.Di
import com.svdatcore.datload.desktop.repository.AppRepository
import com.svdatcore.datload.desktop.ui.Ui
import com.svdatcore.datload.desktop.utils.GlobalAppExceptionHandler
import com.svdatcore.datload.desktop.nativemessaging.NativeMessaging
import com.svdatcore.datload.desktop.utils.renderapi.CustomRenderApi
import com.svdatcore.datload.desktop.utils.singleInstance.SingleInstanceInitialized
import com.svdatcore.datload.integration.Integration
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.quota.DataQuotaGuard
import com.svdatcore.datload.shared.util.appinfo.PreviousVersion
import com.svdatcore.datload.shared.util.keepawake.KeepAwakeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.time.Duration.Companion.seconds

/**
 * Main gui application startup
 */

class MainApplication : AutoCloseable,
    KoinComponent {
    private val downloadSystem: DownloadSystem by inject()
    private val appRepository: AppRepository by inject()
    private val integration: Integration by inject()
    private val dataQuotaGuard: DataQuotaGuard by inject()
    private val previousVersion: PreviousVersion by inject()
    private val keepAwakeManager: KeepAwakeManager by inject()
    private val customRenderApi: CustomRenderApi by inject()

    private val browserNativeMessaging: NativeMessaging by inject()
    private val browserExtension: BrowserExtension by inject()
    private val applicationScope: CoroutineScope by inject()
    private val appVersionTracker: AppVersionTracker by inject()
    private val updateManager: UpdateManager by inject()
    private val automaticUpdater: AutomaticUpdater by inject()
    fun start(
        appArguments: AppArguments,
        globalAppExceptionHandler: GlobalAppExceptionHandler,
    ) {
        try {
            runBlocking {
                //make sure to not get any dependency until boot the DI Container
                Di.boot()
                // it's better to organize these list of boot functions in a separate class

                // boot configs from the storage so download manager can use them on boot!
                customRenderApi.boot()
                appRepository.boot()
                integration.boot()
                downloadSystem.boot()
                dataQuotaGuard.boot()
                previousVersion.boot()
                keepAwakeManager.boot()
                //waiting for compose kmp to add multi launcher to nativeDistributions,the PR is already exists but not merger
                //or maybe I should use a custom solution
                browserNativeMessaging.boot()
                browserExtension.boot()
                Ui.boot(appArguments)
                applicationScope.launch { keepUpToDate() }
                // at this point the single instance is fully functional
                // we can signal ipc that we are ready to accept requests
                SingleInstanceInitialized.boot()
                // start the gui
                Ui.start(globalAppExceptionHandler)
            }
        } catch (e: Exception) {
            globalAppExceptionHandler.onProcessIsUseless()
            throw e
        }
    }

    private suspend fun keepUpToDate() {
        if (appVersionTracker.isUpgraded()) {
            // the list of the downloads is not ready at once
            delay(5.seconds)
            updateManager.cleanDownloadedFiles()
        }
        automaticUpdater.run()
    }

    override fun close() {
        //nothing yet!
    }
}
