package com.svdatcore.datload.desktop.storage

import androidx.datastore.core.DataStore
import arrow.optics.Lens
import com.svdatcore.datload.shared.storage.SpeedLimitMode
import com.svdatcore.datload.shared.storage.appsettings.AppSettingsModel
import com.svdatcore.datload.shared.storage.appsettings.BaseAppSettingsStorage
import com.svdatcore.datload.shared.storage.appsettings.PlatformAppSettingsModel
import com.svdatcore.datload.shared.storage.appsettings.*
import com.svdatcore.datload.shared.util.ConfigBaseSettingsByJson
import com.svdatcore.datload.shared.util.ui.theme.DEFAULT_UI_SCALE
import com.svdatcore.core.util.logger.thisLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

private val fontLens: Lens<AppSettingsModel, String?>
    get() = Lens(
        get = {
            it.font
        },
        set = { s, f ->
            s.copy(font = f)
        }
    )
// use null for default scale!
private val uiScaleLens: Lens<PlatformAppSettingsModel, Float>
    get() = Lens(
        get = {
            it.uiScale ?: DEFAULT_UI_SCALE
        },
        set = { s, f ->
            s.copy(uiScale = f.takeIf { it != DEFAULT_UI_SCALE })
        }
    )
private val languageLens: Lens<PlatformAppSettingsModel, String?>
    get() = Lens(
        get = {
            it.language
        },
        set = { s, f ->
            s.copy(language = f)
        }
    )

class AppSettingsStorage(
    settings: DataStore<AppSettingsModel>,
) : BaseAppSettingsStorage,
    ConfigBaseSettingsByJson<AppSettingsModel>(settings) {
    override val theme = from(AppSettingsModel.theme)
    override val defaultDarkTheme = from(AppSettingsModel.defaultDarkTheme)
    override val defaultLightTheme = from(AppSettingsModel.defaultLightTheme)

    override val selectedLanguage = from(languageLens)
    override val font = from(fontLens)
    override val uiScale = from(uiScaleLens)
    val mergeTopBarWithTitleBar = from(AppSettingsModel.mergeTopBarWithTitleBar)
    val useNativeMenuBar = from(AppSettingsModel.useNativeMenuBar)
    override val showIconLabels = from(AppSettingsModel.showIconLabels)
    override val useRelativeDateTime = from(AppSettingsModel.useRelativeDateTime)
    val useSystemTray = from(AppSettingsModel.useSystemTray)
    override val threadCount = from(AppSettingsModel.threadCount)
    override val maxConcurrentDownloads = from(AppSettingsModel.maxConcurrentDownloads)
    override val dynamicPartCreation = from(AppSettingsModel.dynamicPartCreation)
    override val useServerLastModifiedTime = from(AppSettingsModel.useServerLastModifiedTime)
    override val appendExtensionToIncompleteDownloads = from(AppSettingsModel.appendExtensionToIncompleteDownloads)
    override val useSparseFileAllocation = from(AppSettingsModel.useSparseFileAllocation)
    override val useAverageSpeed = from(AppSettingsModel.useAverageSpeed)
    override val maxDownloadRetryCount = from(AppSettingsModel.maxDownloadRetryCount)
    override val showDownloadProgressDialog = from(AppSettingsModel.showDownloadProgressDialog)
    override val showDownloadCompletionDialog = from(AppSettingsModel.showDownloadCompletionDialog)
    override val useSpeedLimit: MutableStateFlow<SpeedLimitMode> = from(AppSettingsModel.useSpeedLimit)
    override val speedLimit = from(AppSettingsModel.speedLimit)
    override val minPartSize = from(AppSettingsModel.minPartSize)
    override val autoStartOnBoot = from(AppSettingsModel.autoStartOnBoot)
    override val automaticUpdates = from(AppSettingsModel.automaticUpdates)
    override val notificationSound = from(AppSettingsModel.notificationSound)
    override val generalNotificationSound = from(AppSettingsModel.generalNotificationSound)
    override val errorNotificationSound = from(AppSettingsModel.errorNotificationSound)
    override val successNotificationSound = from(AppSettingsModel.successNotificationSound)
    override val addedNotificationSound = from(AppSettingsModel.addedNotificationSound)
    override val popupNotificationSound = from(AppSettingsModel.popupNotificationSound)
    override val defaultDownloadFolder = from(AppSettingsModel.defaultDownloadFolder)
    override val apiEnabled = from(AppSettingsModel.apiEnabled)
    override val apiPort = from(AppSettingsModel.apiPort)
    override val apiAuthEnabled = from(AppSettingsModel.apiAuthEnabled)
    override val apiAuthKey = from(AppSettingsModel.apiAuthKey)
    override val trackDeletedFilesOnDisk = from(AppSettingsModel.trackDeletedFilesOnDisk)
    override val deletePartialFileOnDownloadCancellation =
        from(AppSettingsModel.deletePartialFileOnDownloadCancellation)
    override val sizeUnit = from(AppSettingsModel.sizeUnit)
    override val speedUnit = from(AppSettingsModel.speedUnit)
    override val ignoreSSLCertificates = from(AppSettingsModel.ignoreSSLCertificates)
    override val useCategoryByDefault = from(AppSettingsModel.useCategoryByDefault)
    override val userAgent = from(AppSettingsModel.userAgent)
    override val blockAddWhenLoading = from(AppSettingsModel.blockAddWhenLoading)

    init {
        scope.launch { keepGeneratedApiKey() }
    }

    /**
     * A new key is generated each time a file without key is read, and the user may already have given the one of this
     * run to a script. The file is written only in this case: with a key inside, it is equal to the settings in memory.
     */
    private suspend fun keepGeneratedApiKey() {
        try {
            saveData(data.value)
        } catch (e: IOException) {
            thisLogger().e(e) { "can't save the generated key of the API" }
        }
    }
}
