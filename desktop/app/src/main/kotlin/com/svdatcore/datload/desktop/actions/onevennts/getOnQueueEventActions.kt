package com.svdatcore.datload.desktop.actions.onevennts

import com.svdatcore.datload.desktop.PowerActionManager
import com.svdatcore.datload.desktop.antivirus.AntivirusGuard
import com.svdatcore.core.util.desktop.poweraction.PowerActionConfig
import com.svdatcore.datload.desktop.pages.poweractionalert.PowerActionComponent
import com.svdatcore.datload.desktop.storage.DesktopExtraQueueSettings
import com.svdatcore.datload.shared.storage.IExtraQueueSettingsStorage
import com.svdatcore.datload.shared.util.onqueuecompletion.OnQueueCompletionActionProvider
import com.svdatcore.datload.shared.util.onqueuecompletion.OnQueueEventAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.getValue

class DesktopOnQueueEventActionProvider(
    private val desktopExtraQueueSettingsStorage: IExtraQueueSettingsStorage<DesktopExtraQueueSettings>,
    private val antivirusGuard: AntivirusGuard,
    private val scope: CoroutineScope,
) : OnQueueCompletionActionProvider, KoinComponent {
    // TODO: BUG
    // at the moment if I move this to constructor the DI halts
    // probably due to Circular Dependency but no exception is thrown
    // I need to redesign the dependency graph to prevent these sorts of issues!
    private val powerActionManager: PowerActionManager by inject()

    override suspend fun getOnQueueEventActions(queueId: Long): List<OnQueueEventAction> {
        return desktopExtraQueueSettingsStorage.getExtraQueueSettings(queueId).let {
            buildList {
                it.getPowerActionConfigOnFinish()?.let { powerAction ->
                    add(
                        PowerActionOnQueueFinishOrTimeEnd(
                            powerActionManager,
                            powerAction,
                            antivirusGuard,
                            scope,
                        )
                    )
                }
            }
        }
    }
}

class PowerActionOnQueueFinishOrTimeEnd(
    private val powerActionManager: PowerActionManager,
    private val powerActionConfig: PowerActionConfig,
    private val antivirusGuard: AntivirusGuard,
    private val scope: CoroutineScope,
) : OnQueueEventAction {
    override suspend fun onQueueCompleted(queueId: Long) =
        initiateAfterScans(PowerActionComponent.PowerActionReason.QueueWorkFinished)

    override suspend fun onQueueEndTimeReached(queueId: Long) =
        initiateAfterScans(PowerActionComponent.PowerActionReason.QueueEndTimeReached)

    /** The other events of the queues must not wait for the antivirus. */
    private fun initiateAfterScans(reason: PowerActionComponent.PowerActionReason) {
        scope.launch {
            antivirusGuard.awaitScans()
            powerActionManager.initiatePowerAction(powerActionConfig, reason)
        }
    }
}
