package com.svdatcore.datload.desktop.pages.singleDownloadPage

import arrow.optics.copy
import com.svdatcore.datload.desktop.storage.DesktopExtraDownloadItemSettings
import com.svdatcore.datload.desktop.storage.PageStatesStorage
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.pagemanager.DownloadErrorDialogManager
import com.svdatcore.datload.shared.repository.BaseAppRepository
import com.svdatcore.datload.shared.singledownloadpage.BaseSingleDownloadComponent
import com.svdatcore.datload.shared.storage.appsettings.BaseAppSettingsStorage
import com.svdatcore.datload.shared.storage.ExtraDownloadSettingsStorage
import com.svdatcore.datload.shared.ui.configurable.item.BooleanConfigurable
import com.svdatcore.datload.shared.util.*
import com.arkivanov.decompose.ComponentContext
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.desktop.poweraction.PowerActionConfig
import com.svdatcore.core.util.flow.mapTwoWayStateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.update
import org.koin.core.component.get
import kotlin.getValue

class DesktopSingleDownloadComponent(
    ctx: ComponentContext,
    downloadItemOpener: DownloadItemOpener,
    downloadErrorDialogManager: DownloadErrorDialogManager,
    onDismiss: () -> Unit,
    downloadId: Long,
    extraDownloadSettingsStorage: ExtraDownloadSettingsStorage<DesktopExtraDownloadItemSettings>,
    downloadSystem: DownloadSystem,
    appSettings: BaseAppSettingsStorage,
    appRepository: BaseAppRepository,
    applicationScope: CoroutineScope,
    fileIconProvider: FileIconProvider,
) : BaseSingleDownloadComponent<DesktopExtraDownloadItemSettings>(
    ctx = ctx,
    downloadItemOpener = downloadItemOpener,
    downloadErrorDialogManager = downloadErrorDialogManager,
    onDismiss = onDismiss,
    downloadId = downloadId,
    extraDownloadSettingsStorage = extraDownloadSettingsStorage,
    downloadSystem = downloadSystem,
    appSettings = appSettings,
    appRepository = appRepository,
    applicationScope = applicationScope,
    fileIconProvider = fileIconProvider,
) {
    private val singleDownloadPageStateToPersist by lazy {
        get<PageStatesStorage>().singleDownloadPageState
    }
    override val defaultShowPartInfo: Boolean = singleDownloadPageStateToPersist.value.showPartInfo

    override fun setShowPartInfo(value: Boolean) {
        super.setShowPartInfo(value)
        singleDownloadPageStateToPersist.update {
            it.copy {
                SingleDownloadPageStateToPersist.showPartInfo.set(value)
            }
        }
    }

    sealed interface Effects : BaseSingleDownloadComponent.Effects.Platform {
        data object BringToFront : Effects
    }

    fun bringToFront() {
        sendEffect(Effects.BringToFront)
    }

    val onCompletion by lazy {
        listOf(
            BooleanConfigurable(
                title = Res.string.download_item_settings_shutdown_on_completion.asStringSource(),
                description = Res.string.download_item_settings_shutdown_on_completion_description.asStringSource(),
                backedBy = extraDownloadItemSettingsFlow.mapTwoWayStateFlow(
                    map = {
                        it.powerActionTypeOnFinish != null
                    },
                    unMap = {
                        copy(
                            powerActionTypeOnFinish = when (it) {
                                true -> PowerActionConfig.Type.Shutdown
                                false -> null
                            },
                        )
                    }
                ),
                describe = {
                    it.asToggledStringSource()
                },
            ),
            BooleanConfigurable(
                title = Res.string.download_item_settings_show_download_completion_dialog.asStringSource(),
                description = Res.string.download_item_settings_show_download_completion_dialog_description.asStringSource(),
                backedBy = itemShouldShowCompletionDialog.mapTwoWayStateFlow(
                    map = {
                        it ?: globalShowCompletionDialog.value
                    },
                    unMap = { it }
                ),
                describe = {
                    it.asToggledStringSource()
                },
            ),
        )
    }

    data class Config(
        override val id: Long
    ) : BaseSingleDownloadComponent.Config
}


