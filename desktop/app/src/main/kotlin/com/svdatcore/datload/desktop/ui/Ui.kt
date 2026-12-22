package com.svdatcore.datload.desktop.ui

import androidx.compose.runtime.*
import androidx.compose.ui.window.application
import com.svdatcore.datload.desktop.AppArguments
import com.svdatcore.datload.desktop.AppComponent
import com.svdatcore.datload.desktop.AppEffects
import com.svdatcore.datload.desktop.actions.gotoSettingsAction
import com.svdatcore.datload.desktop.actions.newDownloadFromClipboardAction
import com.svdatcore.datload.desktop.actions.requestExitAction
import com.svdatcore.datload.desktop.actions.showDownloadList
import com.svdatcore.datload.desktop.actions.startQueueGroupAction
import com.svdatcore.datload.desktop.actions.stopAllAction
import com.svdatcore.datload.desktop.actions.stopQueueGroupAction
import com.svdatcore.datload.desktop.actions.useSpeedLimiterAction
import com.svdatcore.datload.desktop.pages.about.ShowAboutDialog
import com.svdatcore.datload.desktop.pages.addDownload.ShowAddDownloadDialogs
import com.svdatcore.datload.desktop.pages.batchdownload.BatchDownloadWindow
import com.svdatcore.datload.desktop.pages.siteexplorer.SiteExplorerWindow
import com.svdatcore.datload.desktop.pages.zippreview.ZipPreviewWindow
import com.svdatcore.datload.desktop.pages.browserextension.ShowBrowserExtensionGuide
import com.svdatcore.datload.desktop.pages.category.ShowCategoryDialogs
import com.svdatcore.datload.desktop.pages.checksum.FileChecksumWindow
import com.svdatcore.datload.desktop.pages.confirmexit.ConfirmExit
import com.svdatcore.datload.desktop.pages.credits.translators.ShowTranslators
import com.svdatcore.datload.desktop.pages.downloaderror.DownloadErrorDialog
import com.svdatcore.datload.desktop.pages.editdownload.EditDownloadWindow
import com.svdatcore.datload.desktop.pages.enterurl.EnterNewDownloadWindow
import com.svdatcore.datload.desktop.pages.extenallibs.ShowOpenSourceLibraries
import com.svdatcore.datload.desktop.pages.home.HomeWindow
import com.svdatcore.datload.desktop.pages.newQueue.NewQueueDialog
import com.svdatcore.datload.desktop.pages.perhostsettings.PerHostSettingsWindow
import com.svdatcore.datload.desktop.pages.poweractionalert.PowerActionAlert
import com.svdatcore.datload.desktop.pages.queue.QueuesWindow
import com.svdatcore.datload.desktop.pages.settings.FontManager
import com.svdatcore.datload.desktop.pages.settings.SettingWindow
import com.svdatcore.datload.desktop.pages.singleDownloadPage.ShowDownloadDialogs
import com.svdatcore.datload.desktop.pages.updater.ShowUpdaterDialog
import com.svdatcore.datload.desktop.ui.configurable.comon.CommonConfigurableRenderersForDesktop
import com.svdatcore.datload.desktop.ui.configurable.platform.PlatformConfigurableRenderersForDesktop
import com.svdatcore.datload.desktop.ui.widget.ShowMessageDialogs
import com.svdatcore.datload.desktop.ui.widget.Tray
import com.svdatcore.datload.desktop.utils.AppInfo
import com.svdatcore.datload.desktop.utils.GlobalAppExceptionHandler
import com.svdatcore.datload.desktop.utils.ProvideGlobalExceptionHandler
import com.svdatcore.datload.desktop.utils.isInDebugMode
import com.svdatcore.datload.shared.ui.ProvideCommonSettings
import com.svdatcore.datload.shared.ui.ProvideSizeUnits
import com.svdatcore.datload.shared.ui.configurable.ConfigurableRendererRegistry
import com.svdatcore.datload.shared.ui.theme.DatloadTheme
import com.svdatcore.datload.shared.ui.theme.ThemeManager
import com.svdatcore.datload.shared.ui.widget.NotificationManager
import com.svdatcore.datload.shared.ui.widget.ProvideLanguageManager
import com.svdatcore.datload.shared.ui.widget.ProvideNotificationManager
import com.svdatcore.datload.shared.ui.widget.useNotification
import com.svdatcore.datload.shared.util.mvi.HandleEffects
import com.svdatcore.datload.shared.util.ui.ProvideDebugInfo
import com.svdatcore.datload.resources.icons.DatloadIcons
import com.svdatcore.datload.resources.icons.AppIconMonochrome
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.core.util.compose.action.buildMenu
import com.svdatcore.core.util.compose.localizationmanager.LanguageManager
import com.svdatcore.core.util.desktop.PlatformDockToggler
import com.svdatcore.core.util.desktop.mac.event.MacEventHandler
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isMac
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject
import kotlin.time.Duration.Companion.seconds

object Ui : KoinComponent {
    val scope: CoroutineScope by inject()
    val appComponent: AppComponent = get()
    val themeManager: ThemeManager = get()
    val fontManager: FontManager = get()
    val languageManager: LanguageManager = get()
    val notificationManager: NotificationManager = get()
    fun boot(
        appArguments: AppArguments,
    ) {
        themeManager.boot()
        fontManager.boot()
        languageManager.boot()
        if (!appArguments.startSilent) {
            appComponent.openHome()
        }
        if (Platform.isMac()) {
            MacEventHandler.configure(
                onClickIcon = appComponent::activateHomeIfNotOpen,
                onAboutClick = {
                    appComponent.showAboutPage.value = true
                },
                onSettingsClick = appComponent::openSettings,
                onQuit = {
                    scope.launch { appComponent.requestExitApp() }
                }
            )
        }
    }

    fun start(
        globalAppExceptionHandler: GlobalAppExceptionHandler,
    ) {
        application {
            ProvideLocalProviders(
                languageManager = languageManager,
                appComponent = appComponent,
                themeManager = themeManager,
                fontManager = fontManager,
                globalAppExceptionHandler = globalAppExceptionHandler,
                notificationManager = notificationManager,
            ) {
                HandleEffectsForApp(appComponent)
                SystemTray(appComponent)

                HomeWindow(appComponent)
                SettingWindow(appComponent)
                QueuesWindow(appComponent)
                BatchDownloadWindow(appComponent)
                SiteExplorerWindow(appComponent)
                ZipPreviewWindow(appComponent)
                EditDownloadWindow(appComponent)
                EnterNewDownloadWindow(appComponent)
                ShowAddDownloadDialogs(appComponent, onRequestZipPreview = appComponent.tools::openZipPreview)
                ShowDownloadDialogs(appComponent)
                ShowCategoryDialogs(appComponent)
                FileChecksumWindow(appComponent)
                ShowUpdaterDialog(appComponent.updater)
                ShowAboutDialog(appComponent)
                ShowBrowserExtensionGuide(appComponent)
                NewQueueDialog(appComponent)
                ShowMessageDialogs(appComponent)
                ShowOpenSourceLibraries(appComponent)
                ShowTranslators(appComponent)
                ConfirmExit(appComponent)
                PowerActionAlert(appComponent)
                PerHostSettingsWindow(appComponent)
                DownloadErrorDialog(appComponent)
            }
        }
    }
}

@Composable
private fun ProvideLocalProviders(
    languageManager: LanguageManager,
    themeManager: ThemeManager,
    fontManager: FontManager,
    appComponent: AppComponent,
    notificationManager: NotificationManager,
    globalAppExceptionHandler: GlobalAppExceptionHandler,
    content: @Composable () -> Unit
) {
    val theme by themeManager.currentThemeColor.collectAsState()
    val fontFamily by fontManager.currentFontFamily.collectAsState()
    val configurableRendererRegistry = remember {
        ConfigurableRendererRegistry {
            listOf(
                PlatformConfigurableRenderersForDesktop,
                CommonConfigurableRenderersForDesktop,
            ).forEach {
                it.getAllRenderers().forEach { (key, renderer) ->
                    this.register(key, renderer)
                }
            }
        }
    }
    ProvideDebugInfo(AppInfo.isInDebugMode()) {
        ProvideLanguageManager(languageManager) {
            ProvideCommonSettings(
                appSettings = appComponent.appSettings,
                configurableRendererRegistry = configurableRendererRegistry,
                iconProvider = appComponent.iconFromUriResolver
            ) {
                ProvideNotificationManager(notificationManager) {
                    DatloadTheme(
                        myColors = theme,
                        fontFamily = fontFamily,
                        uiScale = appComponent.uiScale.collectAsState().value
                    ) {
                        ProvideGlobalExceptionHandler(globalAppExceptionHandler) {
                            ProvideSizeUnits(appComponent.appRepository) {
                                content()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HandleEffectsForApp(appComponent: AppComponent) {
    val notificationManager = useNotification()
    val scope = rememberCoroutineScope()
    HandleEffects(appComponent) {
        when (it) {
            is AppEffects.SimpleNotificationNotification -> {
                scope.launch {
                    withTimeout(5.seconds) {
                        notificationManager.showNotification(it.notificationModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemTray(
    component: AppComponent,
) {
    val useSystemTray by component.useSystemTray.collectAsState()
    if (useSystemTray) {
        LaunchedEffect(Unit) { PlatformDockToggler.hide() }
        val menu = remember {
            buildMenu {
                +showDownloadList
                separator()
                +newDownloadFromClipboardAction
                separator()
                +startQueueGroupAction
                +stopQueueGroupAction
                +stopAllAction
                separator()
                +useSpeedLimiterAction
                +gotoSettingsAction
                separator()
                +requestExitAction
            }
        }
        Tray(
            icon = MyIcons.appIcon,
            monochromeIcon = DatloadIcons.AppIconMonochrome,
            tooltip = AppInfo.displayName,
            primaryAction = { showDownloadList.onClick() },
            menu = menu,
        )
    } else {
        LaunchedEffect(Unit) { PlatformDockToggler.show() }
    }
}
