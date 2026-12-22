package com.svdatcore.datload.desktop.actions

import com.svdatcore.datload.desktop.AppComponent
import com.svdatcore.datload.desktop.deeplink.DeepLinkRegistration
import com.svdatcore.datload.shared.util.SharedConstants
import com.svdatcore.datload.desktop.di.Di
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.desktop.utils.AppInfo
import com.svdatcore.datload.desktop.utils.DesktopEntryCreator
import com.svdatcore.datload.desktop.utils.isAppInstalled
import com.svdatcore.datload.desktop.window.Browser
import com.svdatcore.core.util.compose.action.MenuItem
import com.svdatcore.core.util.compose.action.buildMenu
import com.svdatcore.core.util.compose.action.simpleAction
import com.svdatcore.datload.shared.util.getIcon
import com.svdatcore.datload.shared.util.getName
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.action.createCheckForUpdateAction
import com.svdatcore.datload.shared.action.createDownloadFromClipboardAction
import com.svdatcore.datload.shared.action.createNewDownloadAction
import com.svdatcore.datload.shared.action.createNewQueueAction
import com.svdatcore.datload.shared.action.createOpenAboutPage
import com.svdatcore.datload.shared.action.createOpenBatchDownloadAction
import com.svdatcore.datload.shared.action.createOpenOpenSourceThirdPartyLibrariesPage
import com.svdatcore.datload.shared.action.createOpenQueuesAction
import com.svdatcore.datload.shared.action.createOpenSettingsAction
import com.svdatcore.datload.shared.action.createPerHostSettingsPage
import com.svdatcore.datload.shared.action.createRequestExitAction
import com.svdatcore.datload.shared.action.createSpeedLimitGroupAction
import com.svdatcore.datload.shared.action.createStartQueueGroupAction
import com.svdatcore.datload.shared.action.createStopQueueGroupAction
import com.svdatcore.core.downloader.queue.activeQueuesFlow
import com.svdatcore.core.util.URLOpener
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.desktop.PlatformAppActivator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.*
import org.koin.core.component.get

private val appComponent = Di.get<AppComponent>()
private val scope = Di.get<CoroutineScope>()
private val downloadSystem = appComponent.downloadSystem

private val activeQueuesFlow = downloadSystem
    .queueManager
    .activeQueuesFlow()
    .stateIn(
        scope,
        SharingStarted.WhileSubscribed(),
        emptyList()
    )

// desktop
val stopAllAction = createDesktopStopAllAction(scope, downloadSystem, appComponent, activeQueuesFlow)
val newDownloadAction = createNewDownloadAction(appComponent)
val newDownloadFromClipboardAction = createDownloadFromClipboardAction(appComponent)
val createDesktopEntryAction = simpleAction(
    Res.string.create_desktop_entry.asStringSource(),
    MyIcons.applicationFile,
    checkEnable = MutableStateFlow(AppInfo.isAppInstalled())
) {
    DesktopEntryCreator.createLinuxDesktopEntry()
}
val registerDeeplinkAction = simpleAction(
    Res.string.register_deeplink.asStringSource(),
    MyIcons.link,
    checkEnable = MutableStateFlow(DeepLinkRegistration.canBeRegistered())
) {
    DeepLinkRegistration.register()
}
val unregisterDeeplinkAction = simpleAction(
    Res.string.unregister_deeplink.asStringSource(),
    MyIcons.remove,
    checkEnable = MutableStateFlow(DeepLinkRegistration.canBeRegistered())
) {
    DeepLinkRegistration.unregister()
}
val showDownloadList = simpleAction(
    Res.string.show_downloads.asStringSource(),
    MyIcons.download,
) {
    PlatformAppActivator.active()
    appComponent.openHome()
}
val browserIntegrations = MenuItem.SubMenu(
    title = Res.string.download_browser_integration.asStringSource(),
    icon = MyIcons.download,
    items = buildMenu {
        for (browserExtension in SharedConstants.browserIntegrations) {
            item(
                title = browserExtension.type.getName().asStringSource(),
                icon = browserExtension.type.getIcon(),
                onClick = {
                    val storePage = browserExtension.url
                    if (storePage == null) {
                        appComponent.openBrowserExtensionGuide()
                    } else if (Browser.getBrowserByType(browserExtension.type)?.openLink(storePage) != true) {
                        URLOpener.openUrl(storePage)
                    }
                }
            )
        }
    }
)


// commonUsage but with desktop implementations
val newQueueAction = createNewQueueAction(scope, appComponent)
val openQueuesAction = createOpenQueuesAction(appComponent)
val openAboutAction = createOpenAboutPage(appComponent)
val checkForUpdateAction = createCheckForUpdateAction(appComponent.updater)
val gotoSettingsAction = createOpenSettingsAction(appComponent)
val useSpeedLimiterAction = createSpeedLimitGroupAction(appComponent.appRepository)
val perHostSettings = createPerHostSettingsPage(appComponent)
val requestExitAction = createRequestExitAction(scope, appComponent)
val startQueueGroupAction = createStartQueueGroupAction(scope, appComponent.downloadSystem.queueManager)
val stopQueueGroupAction = createStopQueueGroupAction(scope, activeQueuesFlow)
val batchDownloadAction = createOpenBatchDownloadAction(appComponent)
val importListAction = simpleAction(
    Res.string.download_list_import.asStringSource(),
    MyIcons.file,
) {
    appComponent.tools.importList()
}
val exportListAction = simpleAction(
    Res.string.download_list_export.asStringSource(),
    MyIcons.share,
) {
    appComponent.tools.exportList()
}
val siteExplorerAction = simpleAction(
    Res.string.site_explorer.asStringSource(),
    MyIcons.earth,
) {
    appComponent.tools.openSiteExplorer()
}
val openOpenSourceThirdPartyLibraries = createOpenOpenSourceThirdPartyLibrariesPage(appComponent)
