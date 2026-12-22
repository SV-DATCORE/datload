package com.svdatcore.datload.android.pages.settings

import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.datload.android.storage.AppSettingsStorage
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.android.util.pagemanager.PermissionsPageManager
import com.svdatcore.datload.shared.pagemanager.PerHostSettingsPageManager
import com.svdatcore.datload.shared.repository.BaseAppRepository
import com.svdatcore.datload.shared.settings.BaseSettingsComponent
import com.svdatcore.datload.shared.settings.CommonSettings
import com.svdatcore.datload.shared.settings.DataQuotaSettings
import com.svdatcore.datload.shared.util.quota.DataQuotaStorage
import com.svdatcore.datload.shared.storage.impl.DNSStorage
import com.svdatcore.datload.shared.ui.configurable.ConfigurableGroup
import com.svdatcore.datload.shared.ui.theme.ThemeManager
import com.svdatcore.datload.shared.util.proxy.ProxyManager
import com.arkivanov.decompose.ComponentContext
import com.svdatcore.core.util.compose.localizationmanager.LanguageManager
import com.svdatcore.core.util.flow.mapStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.getValue

class AndroidSettingsComponent(
    ctx: ComponentContext,
    perHostSettingsPageManager: PerHostSettingsPageManager,
    permissionsPageManager: PermissionsPageManager,
) : BaseSettingsComponent(
    ctx
), KoinComponent {
    private val appSettings by inject<AppSettingsStorage>()
    private val appRepository by inject<BaseAppRepository>()
    private val proxyManager by inject<ProxyManager>()
    private val dnsStorage by inject<DNSStorage>()
    private val dataQuotaStorage by inject<DataQuotaStorage>()
    private val themeManager by inject<ThemeManager>()
    private val languageManager by inject<LanguageManager>()
    override val configurables: StateFlow<List<ConfigurableGroup>> = MutableStateFlow(
        listOf(
            ConfigurableGroup(
                mainConfigurable = CommonSettings.themeConfig(themeManager, scope),
                nestedVisible = themeManager.currentThemeInfo.mapStateFlow {
                    it.id == ThemeManager.systemThemeInfo.id
                },
                nestedConfigurable = listOfNotNull(
                    CommonSettings.defaultDarkThemeConfig(themeManager, scope),
                    CommonSettings.defaultLightThemeConfig(themeManager, scope),
                )
            ),
            ConfigurableGroup(
                nestedConfigurable = listOf(
                    CommonSettings.languageConfig(languageManager, scope),
                    CommonSettings.uiScaleConfig(appSettings),
                )
            ),
            ConfigurableGroup(
                nestedConfigurable = listOfNotNull(
                    CommonSettings.useRelativeDateTime(appSettings),
                )
            ),
            ConfigurableGroup(
                nestedConfigurable = listOf(
                    CommonSettings.autoStartConfig(appSettings),
                    CommonSettings.automaticUpdates(
                        appSettings,
                        description = Res.string.settings_automatic_updates_description_with_confirmation
                            .asStringSource(),
                    ),
                )
            ),
            ConfigurableGroup(
                nestedConfigurable = listOf(
                    CommonSettings.sizeUnit(appRepository, scope),
                    CommonSettings.speedUnit(appRepository, scope),
                    CommonSettings.useAverageSpeedConfig(appRepository),
                )
            ),
            ConfigurableGroup(
                mainConfigurable = CommonSettings.playSoundNotification(appSettings),
                nestedVisible = appSettings.notificationSound,
                nestedConfigurable = listOf(
                    CommonSettings.addedNotificationSound(appSettings),
                    CommonSettings.successNotificationSound(appSettings),
                    CommonSettings.errorNotificationSound(appSettings),
                    CommonSettings.generalNotificationSound(appSettings),
                )
            ),
            ConfigurableGroup(
                nestedConfigurable = listOf(
                    CommonSettings.autoShowDownloadProgressWindow(appSettings),
                    CommonSettings.showDownloadFinishWindow(appSettings),
                )
            ),
            // download engine

            ConfigurableGroup(
                nestedConfigurable = listOf(
                    CommonSettings.defaultDownloadFolderConfig(appSettings),
                    CommonSettings.useCategoryByDefault(appSettings),
                )
            ),
            ConfigurableGroup(
                nestedConfigurable = listOf(
                    CommonSettings.useSpeedLimitConfig(appRepository),
                    CommonSettings.speedLimitConfig(appRepository),
                    CommonSettings.threadCountConfig(appRepository),
                    CommonSettings.maxConcurrentDownloads(appRepository),
                    CommonSettings.maxDownloadRetryCount(appRepository),
                    CommonSettings.dynamicPartDownloadConfig(appRepository),
                    CommonSettings.minPartSize(appRepository),
                )
            ),
            ConfigurableGroup(
                mainConfigurable = DataQuotaSettings.isEnabled(dataQuotaStorage, appRepository),
                nestedVisible = dataQuotaStorage.isEnabled,
                nestedConfigurable = listOf(
                    DataQuotaSettings.maxBytes(dataQuotaStorage, appRepository),
                    DataQuotaSettings.periodHours(dataQuotaStorage),
                )
            ),
            ConfigurableGroup(
                nestedConfigurable = listOf(
                    CommonSettings.perHostSettings(perHostSettingsPageManager),
                    CommonSettings.blockAddWhenLoading(appSettings),
                )
            ),
            ConfigurableGroup(
                nestedConfigurable = listOf(
                    CommonSettings.proxyConfig(proxyManager),
                    CommonSettings.dnsConfig(dnsStorage),
                    CommonSettings.userAgent(appSettings),
                    CommonSettings.ignoreSSLCertificates(appSettings),
                    CommonSettings.useServerLastModified(appRepository),
                )
            ),
            ConfigurableGroup(
                nestedConfigurable = listOf(
                    CommonSettings.trackDeletedFilesOnDisk(appRepository),
                    CommonSettings.appendExtensionToIncompleteDownloads(appRepository),
                    CommonSettings.deletePartialFileOnDownloadCancellation(appSettings),
                    CommonSettings.useSparseFileAllocation(appRepository),
                )
            ),
            ConfigurableGroup(
                nestedConfigurable = listOf(
                    AndroidSettings.browserIconInLauncher(appSettings),
                )
            ),
            ConfigurableGroup(
                nestedConfigurable = listOf(
                    AndroidSettings.permissionSettings(permissionsPageManager),
                    AndroidSettings.ignoreBatteryOptimizations(),
                    AndroidSettings.cameraPermission(),
                )
            ),

            // browser integration
            // disabled for now
        )
    )

}
