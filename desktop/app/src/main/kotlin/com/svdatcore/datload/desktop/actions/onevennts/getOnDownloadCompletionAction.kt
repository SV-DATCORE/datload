package com.svdatcore.datload.desktop.actions.onevennts

import com.svdatcore.datload.desktop.PowerActionManager
import com.svdatcore.datload.desktop.antivirus.AntivirusGuard
import com.svdatcore.core.util.desktop.poweraction.PowerActionConfig
import com.svdatcore.datload.desktop.pages.poweractionalert.PowerActionComponent
import com.svdatcore.datload.desktop.storage.DesktopExtraDownloadItemSettings
import com.svdatcore.datload.shared.storage.ExtraDownloadSettingsStorage
import com.svdatcore.datload.shared.util.ondownloadcompletion.OnDownloadCompletionAction
import com.svdatcore.datload.shared.util.ondownloadcompletion.OnDownloadCompletionActionProvider
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.getValue

class DesktopOnDownloadCompletionActionProvider(
    private val extraDownloadSettingsStorage: ExtraDownloadSettingsStorage<DesktopExtraDownloadItemSettings>,
    private val antivirusGuard: AntivirusGuard,
    private val scope: CoroutineScope,
) : OnDownloadCompletionActionProvider, KoinComponent {
    // TODO: BUG
    // at the moment if I move this to constructor the DI halts
    // probably due to Circular Dependency Exception
    // I need to redesign the dependency graph to prevent these sorts of issues!
    private val powerActionManager: PowerActionManager by inject()

    override suspend fun getOnDownloadCompletionAction(downloadItem: IDownloadItem): List<OnDownloadCompletionAction> {
        val downloadId = downloadItem.id
        val extraDownloadItemSettings = extraDownloadSettingsStorage.getExtraDownloadItemSettings(downloadId)
        return buildList {
            add(antivirusGuard)
            extraDownloadItemSettings.getPowerActionConfigOnFinish()?.let {
                add(PowerActionOnDownloadFinish(powerActionManager, it, antivirusGuard, scope))
            }
            add(
                CleanExtraSettingsOnDownloadFinish(extraDownloadSettingsStorage)
            )
        }
    }
}

class PowerActionOnDownloadFinish(
    val powerActionManager: PowerActionManager,
    val powerActionConfig: PowerActionConfig,
    private val antivirusGuard: AntivirusGuard,
    private val scope: CoroutineScope,
) : OnDownloadCompletionAction {
    override suspend fun onDownloadCompleted(downloadItem: IDownloadItem) {
        scope.launch {
            antivirusGuard.awaitScans()
            powerActionManager.initiatePowerAction(
                powerActionConfig,
                PowerActionComponent.PowerActionReason.DownloadFinished,
            )
        }
    }
}

