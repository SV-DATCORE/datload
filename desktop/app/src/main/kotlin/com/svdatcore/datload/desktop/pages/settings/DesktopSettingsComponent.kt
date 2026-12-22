package com.svdatcore.datload.desktop.pages.settings

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.svdatcore.datload.desktop.pages.settings.SettingSection.*
import com.svdatcore.datload.desktop.repository.AppRepository
import com.svdatcore.datload.UpdateManager
import com.svdatcore.datload.desktop.storage.AppSettingsStorage
import com.svdatcore.datload.desktop.storage.PageStatesStorage
import com.svdatcore.datload.desktop.utils.renderapi.CustomRenderApi
import com.svdatcore.datload.desktop.deeplink.DeepLinkRegistration
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.pagemanager.PerHostSettingsPageManager
import com.svdatcore.datload.shared.settings.BaseSettingsComponent
import com.svdatcore.datload.shared.settings.CommonSettings
import com.svdatcore.datload.desktop.storage.DownloadToolsStorage
import com.svdatcore.datload.shared.settings.DataQuotaSettings
import com.svdatcore.datload.shared.util.quota.DataQuotaStorage
import com.svdatcore.datload.shared.storage.impl.DNSStorage
import com.svdatcore.datload.shared.ui.configurable.ConfigurableGroup
import com.svdatcore.datload.shared.ui.theme.ThemeManager
import com.svdatcore.datload.shared.util.proxy.ProxyManager
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.arkivanov.decompose.ComponentContext
import com.svdatcore.core.util.compose.IconSource
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.localizationmanager.LanguageManager
import com.svdatcore.core.util.flow.mapStateFlow
import com.svdatcore.core.util.flow.mapTwoWayStateFlow
import kotlinx.coroutines.flow.*
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.time.Duration.Companion.milliseconds

sealed class SettingSection(
    val icon: IconSource,
    val name: StringSource,
) {
    data object Appearance :
        SettingSection(MyIcons.appearance, Res.string.appearance.asStringSource())

    data object Network : SettingSection(MyIcons.network, Res.string.network.asStringSource())
    data object DownloadEngine :
        SettingSection(MyIcons.downloadEngine, Res.string.download_engine.asStringSource())

    data object BrowserIntegration :
        SettingSection(MyIcons.earth, Res.string.browser_integration.asStringSource())
}

interface SettingSectionGetter {
    operator fun get(key: SettingSection): List<ConfigurableGroup>
}

class DesktopSettingsComponent(
    ctx: ComponentContext,
    val perHostSettingsPageManager: PerHostSettingsPageManager,
) : BaseSettingsComponent(ctx),
    KoinComponent {
    private val appSettings by inject<AppSettingsStorage>()
    private val pageStorage by inject<PageStatesStorage>()
    private val appRepository by inject<AppRepository>()
    private val proxyManager by inject<ProxyManager>()
    private val dNSStorage by inject<DNSStorage>()
    private val dataQuotaStorage by inject<DataQuotaStorage>()
    private val downloadToolsStorage by inject<DownloadToolsStorage>()
    private val themeManager by inject<ThemeManager>()
    private val updateManager by inject<UpdateManager>()
    private val languageManager by inject<LanguageManager>()
    private val fontManager by inject<FontManager>()
    private val customRenderApi by inject<CustomRenderApi>()
    private val allConfigs = object : SettingSectionGetter {
        override operator fun get(key: SettingSection): List<ConfigurableGroup> {
            return when (key) {
                Appearance -> listOf(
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
                            DesktopSettings.fontConfig(fontManager, scope),
                            CommonSettings.uiScaleConfig(appSettings),
                        )
                    ),
                    ConfigurableGroup(
                        nestedConfigurable = listOfNotNull(
                            DesktopSettings.useNativeMenuBarConfig(appSettings),
                            DesktopSettings.mergeTopBarWithTitleBarConfig(appSettings),
                            CommonSettings.showIconLabels(appSettings),
                            CommonSettings.useRelativeDateTime(appSettings),
                        )
                    ),
                    ConfigurableGroup(
                        nestedConfigurable = listOfNotNull(
                            CommonSettings.autoStartConfig(appSettings),
                            DesktopSettings.useSystemTray(appSettings),
                            CommonSettings.automaticUpdates(
                                appSettings,
                                description = Res.string.settings_automatic_updates_description.asStringSource(),
                            ).takeIf { updateManager.isUpdateSupported() },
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
                            CommonSettings.popupNotificationSound(appSettings),
                        )
                    ),
                    ConfigurableGroup(
                        nestedConfigurable = listOf(
                            CommonSettings.autoShowDownloadProgressWindow(appSettings),
                            CommonSettings.showDownloadFinishWindow(appSettings),
                        )
                    ),
                    ConfigurableGroup(
                        nestedConfigurable = listOf(
                            DesktopSettings.renderApi(customRenderApi),
                        )
                    )
                )

                Network -> listOf(
                    ConfigurableGroup(
                        nestedConfigurable = listOf(
                            CommonSettings.proxyConfig(proxyManager),
                            CommonSettings.dnsConfig(dNSStorage),
                            CommonSettings.userAgent(appSettings),
                            CommonSettings.ignoreSSLCertificates(appSettings),
                        )
                    )
                )

                BrowserIntegration -> listOf(
                    ConfigurableGroup(
                        groupTitle = MutableStateFlow(Res.string.api.asStringSource()),
                        nestedConfigurable = buildList {
                            add(CommonSettings.browserIntegrationEnabled(appRepository))
                            add(CommonSettings.browserIntegrationPort(appRepository))
                            add(CommonSettings.apiAuthEnabled(appRepository))
                            add(CommonSettings.apiAuthKey(appRepository))
                        }
                    ),
                    ConfigurableGroup(
                        groupTitle = MutableStateFlow(Res.string.deeplink.asStringSource()),
                        nestedVisible = MutableStateFlow(
                            DeepLinkRegistration.isSupported()
                        ),
                        nestedConfigurable = listOf(
                            DesktopSettings.registerDeeplink(),
                            DesktopSettings.unregisterDeeplink(),
                        )
                    )
                )

                DownloadEngine -> listOf(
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
                            CommonSettings.useServerLastModified(appRepository),
                        )
                    ),
                    ConfigurableGroup(
                        nestedConfigurable = listOf(
                            DownloadToolsSettingItems.isClipboardWatched(downloadToolsStorage),
                        )
                    ),
                    ConfigurableGroup(
                        mainConfigurable = DownloadToolsSettingItems.isAntivirusEnabled(downloadToolsStorage),
                        nestedVisible = downloadToolsStorage.isAntivirusEnabled,
                        nestedConfigurable = listOf(
                            DownloadToolsSettingItems.antivirusCommand(downloadToolsStorage),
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
                )
            }
        }
    }

    fun toFront() {
        sendEffect(Effects.BringToFront)
    }

    val settingsPageStateToPersist = MutableStateFlow(pageStorage.settingsPageStorage.value)
    private val _windowSize = settingsPageStateToPersist.mapTwoWayStateFlow(
        map = {
            it.windowSize.let { (x, y) ->
                DpSize(x.dp, y.dp)
            }
        },
        unMap = {
            copy(
                windowSize = it.width.value to it.height.value
            )
        }
    )
    val windowSize = _windowSize.asStateFlow()
    fun setWindowSize(dpSize: DpSize) {
        _windowSize.value = dpSize
    }

    init {
        settingsPageStateToPersist
            .debounce(500.milliseconds)
            .onEach { newValue ->
                pageStorage.settingsPageStorage.update { newValue }
            }.launchIn(scope)
    }

    var pages = listOf(
        Appearance,
        DownloadEngine,
        Network,
        BrowserIntegration,
    )
    private val _currentPage: MutableStateFlow<SettingSection> = MutableStateFlow(Appearance)
    val currentPage: StateFlow<SettingSection> = _currentPage.asStateFlow()
    fun setCurrentPage(section: SettingSection) {
        _currentPage.value = section
        _configurables.value = allConfigs[section]
    }

    private val _configurables = MutableStateFlow(
        allConfigs[currentPage.value]
    )
    override val configurables = _configurables.asStateFlow()

    sealed interface Effects : BaseSettingsComponent.Effects.Platform {
        data object BringToFront : Effects
    }
}
