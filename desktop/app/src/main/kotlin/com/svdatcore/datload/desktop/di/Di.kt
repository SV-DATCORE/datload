package com.svdatcore.datload.desktop.di

import com.svdatcore.datload.github.GithubApi
import com.svdatcore.datload.UpdateDownloadLocationProvider
import com.svdatcore.datload.UpdateManager
import com.svdatcore.datload.desktop.DesktopAddDownloadDialogManager
import com.svdatcore.datload.desktop.AppArguments
import com.svdatcore.datload.integration.IntegrationHandler
import com.svdatcore.datload.desktop.AppComponent
import com.svdatcore.datload.desktop.DesktopDownloadDialogManager
import com.svdatcore.datload.shared.pagemanager.EditDownloadDialogManager
import com.svdatcore.datload.shared.pagemanager.FileChecksumDialogManager
import com.svdatcore.datload.shared.pagemanager.NotificationSender
import com.svdatcore.datload.shared.pagemanager.PerHostSettingsPageManager
import com.svdatcore.datload.shared.pagemanager.QueuePageManager
import com.svdatcore.datload.shared.util.SharedConstants
import com.svdatcore.datload.desktop.PowerActionManager
import com.svdatcore.datload.desktop.antivirus.AntivirusGuard
import com.svdatcore.datload.desktop.antivirus.AntivirusScanner
import com.svdatcore.datload.desktop.clipboard.ClipboardWatcher
import com.svdatcore.datload.desktop.storage.DownloadToolsSettings
import com.svdatcore.datload.desktop.storage.DownloadToolsStorage
import com.svdatcore.datload.desktop.updater.RestartMoment
import com.svdatcore.datload.automatic.AutomaticUpdater
import com.svdatcore.datload.automatic.FileUpdateHistory
import com.svdatcore.datload.desktop.actions.onevennts.DesktopOnDownloadCompletionActionProvider
import com.svdatcore.datload.desktop.actions.onevennts.DesktopOnQueueEventActionProvider
import com.svdatcore.datload.desktop.integration.IntegrationHandlerImp
import com.svdatcore.datload.desktop.pages.category.DesktopCategoryDialogManager
import com.svdatcore.datload.desktop.pages.settings.FontManager
import com.svdatcore.datload.shared.ui.theme.ThemeManager
import com.svdatcore.core.downloader.queue.QueueManager
import com.svdatcore.datload.desktop.repository.AppRepository
import com.svdatcore.datload.desktop.storage.*
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.theme.ISystemThemeDetector
import com.svdatcore.datload.desktop.utils.*
import com.svdatcore.datload.desktop.browserextension.BrowserExtension
import com.svdatcore.datload.desktop.browserextension.BrowserExtensionFiles
import com.svdatcore.datload.desktop.nativemessaging.NativeMessaging
import com.svdatcore.datload.desktop.utils.proxy.AutoConfigurableProxyProviderForDesktop
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloader
import com.svdatcore.datload.desktop.youtube.ui.YouTubeDownloadErrorMapper
import com.svdatcore.datload.desktop.youtube.ui.YouTubeDownloaderInUi
import com.svdatcore.datload.shared.torrent.di.torrentModule
import com.svdatcore.datload.shared.torrent.download.TorrentDownloader
import com.svdatcore.datload.shared.torrent.ui.TorrentDownloadErrorMapper
import com.svdatcore.datload.shared.torrent.ui.TorrentDownloaderInUi
import com.svdatcore.datload.desktop.utils.proxy.DesktopSystemProxySelectorProvider
import com.svdatcore.datload.desktop.utils.proxy.ProxyCachingConfig
import com.svdatcore.datload.desktop.utils.renderapi.CustomRenderApi
import com.svdatcore.datload.integration.model.HLSDownloadCredentialsFromIntegration
import com.svdatcore.datload.integration.model.HttpDownloadCredentialsFromIntegration
import com.svdatcore.datload.integration.model.IDownloadCredentialsFromIntegration
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.svdatcore.core.downloader.DownloadManagerMinimalControl
import com.svdatcore.core.downloader.DownloadSettings
import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.core.downloader.connection.MultiProtocolDownloaderClient
import com.svdatcore.core.downloader.connection.OkHttpHttpDownloaderClient
import com.svdatcore.core.downloader.connection.ftp.FtpDownloaderClient
import com.svdatcore.core.downloader.db.*
import com.svdatcore.core.downloader.monitor.DownloadMonitor
import com.svdatcore.core.downloader.utils.IDiskStat
import com.svdatcore.datload.integration.Integration
import com.svdatcore.datload.resources.DatloadLanguageResources
import com.svdatcore.datload.shared.IApplicationBackgroundTracker
import com.svdatcore.datload.shared.downloaderinui.DownloaderInUiRegistry
import com.svdatcore.datload.shared.downloaderinui.hls.HLSDownloaderInUi
import com.svdatcore.datload.shared.downloaderinui.http.HttpDownloaderInUi
import com.svdatcore.datload.shared.pagemanager.SettingsPageManager
import com.svdatcore.datload.shared.platformApplicationBackgroundTracker
import com.svdatcore.datload.shared.repository.BaseAppRepository
import com.svdatcore.datload.shared.storage.appsettings.BaseAppSettingsStorage
import com.svdatcore.datload.shared.storage.DnsSettings
import com.svdatcore.datload.shared.storage.ExtraDownloadSettingsStorage
import com.svdatcore.datload.shared.storage.ExtraQueueSettingsStorage
import com.svdatcore.datload.shared.storage.IDNSSettingsStorage
import com.svdatcore.datload.shared.storage.IExtraDownloadSettingsStorage
import com.svdatcore.datload.shared.storage.IExtraQueueSettingsStorage
import com.svdatcore.datload.shared.storage.ISelectQueueStorage
import com.svdatcore.datload.shared.storage.PerHostSettingsDatastoreStorage
import com.svdatcore.datload.shared.storage.ProxyDatastoreStorage
import com.svdatcore.datload.shared.storage.SelectQueueSettings
import com.svdatcore.datload.shared.storage.appsettings.DesktopSettingsSchema
import com.svdatcore.datload.shared.storage.impl.DNSStorage
import com.svdatcore.datload.shared.storage.impl.SelectQueueStorage
import com.svdatcore.datload.shared.ui.theme.ThemeSettingsStorage
import com.svdatcore.datload.shared.ui.widget.NotificationManager
import com.svdatcore.datload.shared.updater.UpdateDownloaderViaDownloadSystem
import com.svdatcore.datload.shared.util.AppVersion
import com.svdatcore.datload.shared.util.DefinedPaths
import com.svdatcore.datload.shared.util.DesktopDiskStat
import com.svdatcore.datload.shared.util.DesktopSystemThemeDetector
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import com.svdatcore.datload.shared.util.UserAgentProviderFromSettings
import com.svdatcore.datload.shared.util.*
import com.svdatcore.datload.updateapplier.DesktopDirectLinkUpdateApplier
import com.svdatcore.datload.updateapplier.UpdateApplier
import com.svdatcore.core.downloader.DownloadManager
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import org.koin.core.component.KoinComponent
import org.koin.core.context.startKoin
import org.koin.dsl.bind
import org.koin.dsl.module
import com.svdatcore.datload.updatechecker.GithubUpdateChecker
import com.svdatcore.datload.updatechecker.UpdateChecker
import com.svdatcore.core.util.AppVersionTracker
import com.svdatcore.datload.shared.util.appinfo.PreviousVersion
import com.svdatcore.datload.shared.util.autoremove.RemovedDownloadsFromDiskTracker
import com.svdatcore.datload.shared.util.category.*
import com.svdatcore.datload.shared.util.di.BaseOKHttpClientQualifier
import com.svdatcore.datload.shared.util.dns.AppDns
import com.svdatcore.datload.desktop.youtube.ytdlp.YouTubeProxy
import com.svdatcore.datload.shared.util.dns.DnsOptionProvider
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapperRegistryFactory
import com.svdatcore.datload.shared.util.downloaderror.faileddownloads.FailedDownloadErrorStorageInMemory
import com.svdatcore.datload.shared.util.downloaderror.faileddownloads.FailedDownloads
import com.svdatcore.datload.shared.util.downloaderror.faileddownloads.IFailedDownloadErrorStorage
import com.svdatcore.datload.shared.util.keepawake.KeepAwakeManager
import com.svdatcore.datload.shared.util.keepawake.platformKeepAwake
import com.svdatcore.datload.shared.util.notification.INotificationSettingsStorage
import com.svdatcore.datload.shared.util.ondownloadcompletion.OnDownloadCompletionActionProvider
import com.svdatcore.datload.shared.util.ondownloadcompletion.OnDownloadCompletionActionRunner
import com.svdatcore.datload.shared.util.onqueuecompletion.OnQueueEventActionRunner
import com.svdatcore.datload.shared.util.onqueuecompletion.OnQueueCompletionActionProvider
import com.svdatcore.datload.shared.util.perhostsettings.IPerHostSettingsStorage
import com.svdatcore.datload.shared.util.perhostsettings.PerHostSettingsItem
import com.svdatcore.datload.shared.util.perhostsettings.PerHostSettingsManager
import com.svdatcore.datload.shared.util.ui.IMyIcons
import com.svdatcore.datload.shared.util.proxy.IProxyStorage
import com.svdatcore.datload.shared.util.proxy.ProxyData
import com.svdatcore.datload.shared.util.proxy.ProxyManager
import com.svdatcore.datload.shared.util.quota.DataQuota
import com.svdatcore.datload.shared.util.quota.DataQuotaGuard
import com.svdatcore.datload.shared.util.quota.DataQuotaStorage
import com.svdatcore.datload.shared.util.quota.DownloadSystemQuotaDownloads
import com.svdatcore.datload.shared.util.siteexplorer.SiteExplorer
import com.svdatcore.datload.shared.util.zip.RemoteZip
import com.svdatcore.datload.shared.util.systemusage.SystemUsageMonitor
import com.svdatcore.datload.shared.util.systemusage.platformSystemUsageMonitor
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.svdatcore.core.downloader.DownloaderRegistry
import com.svdatcore.core.downloader.connection.UserAgentProvider
import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategyProvider
import com.svdatcore.core.downloader.connection.proxy.SystemProxySelectorProvider
import com.svdatcore.core.downloader.downloaditem.DownloadJob
import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.core.downloader.downloaditem.hls.HLSDownloader
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadItem
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloader
import com.svdatcore.core.downloader.monitor.DownloadItemStateFactory
import com.svdatcore.core.downloader.monitor.IDownloadMonitor
import com.svdatcore.core.downloader.queue.ManualDownloadQueue
import com.svdatcore.core.downloader.utils.EmptyFileCreator
import com.svdatcore.core.util.compose.IIconResolver
import com.svdatcore.core.util.compose.localizationmanager.LanguageManager
import com.svdatcore.core.util.compose.localizationmanager.LanguageSourceProvider
import com.svdatcore.core.util.compose.localizationmanager.LanguageStorage
import com.svdatcore.core.util.config.datastore.createSchemaBasedDatastore
import com.svdatcore.core.util.config.datastore.kotlinxSerializationDataStore
import com.svdatcore.core.util.startup.AbstractStartupManager
import com.svdatcore.core.util.startup.Startup
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import okhttp3.Protocol
import okhttp3.internal.tls.OkHostnameVerifier

val downloaderModule = module {
    single<IDownloadQueueDatabase> {
        val definedPaths = get<DefinedPaths>()

        DownloadQueueFileStorageDatabase(
            queueFolder = get<DownloadFoldersRegistry>().registerAndGet(
                definedPaths.queuesDir
            ),
            fileSaver = get(),
        )
    }
    single<IDownloadListDb> {
        val definedPaths = get<DefinedPaths>()
        DownloadListFileStorage(
            downloadListFolder = get<DownloadFoldersRegistry>().registerAndGet(
                definedPaths.downloadListDir
            ),
            fileSaver = get(),
        )
    }
    single {
        TransactionalFileSaver(get())
    }
    single<IDownloadPartListDb> {
        val definedPaths = get<DefinedPaths>()
        PartListFileStorage(
            get<DownloadFoldersRegistry>().registerAndGet(
                definedPaths.partsDir
            ),
            get()
        )
    }
    single<IDiskStat> {
        DesktopDiskStat()
    }
    single<ISystemThemeDetector> {
        DesktopSystemThemeDetector()
    }
    single {
        QueueManager(get(), get())
    }
    single {
        DownloadFoldersRegistry()
    }
    single {
        DownloadSettings(
            8,
        )
    }
    single {
        ProxyManager(
            get()
        )
    }.bind<ProxyStrategyProvider>()
    single {
        ProxyCachingConfig.default()
    }
    single<AutoConfigurableProxyProvider> {
        AutoConfigurableProxyProviderForDesktop(get())
    }
    single<SystemProxySelectorProvider> {
        DesktopSystemProxySelectorProvider(get())
    }
    single<UserAgentProvider> {
        UserAgentProviderFromSettings(get())
    }
    single<HttpDownloaderClient> {
        val webClient: OkHttpClient = get()
        MultiProtocolDownloaderClient(
            http = OkHttpHttpDownloaderClient(webClient, get(), get(), get(), get()),
            ftp = FtpDownloaderClient(webClient.dns, get(), get(), get()),
        )
    }
    single {
        val downloadSettings: DownloadSettings = get()
        EmptyFileCreator(
            diskStat = get(),
            useSparseFile = { downloadSettings.useSparseFileAllocation }
        )
    }
    single {
        HLSDownloader(inject())
    }
    single {
        HLSDownloaderInUi(get(), get())
    }
    single {
        HttpDownloader(inject())
    }
    single {
        HttpDownloaderInUi(get(), get())
    }
    single {
        DownloaderInUiRegistry().apply {
            // the first one that supports a link is chosen, and the HTTP downloader takes them all
            add(get<YouTubeDownloaderInUi>())
            add(get<TorrentDownloaderInUi>())
            add(get<HttpDownloaderInUi>())
            add(get<HLSDownloaderInUi>())
        }
    }.bind<DownloadItemStateFactory<IDownloadItem, DownloadJob>>()
    single {
        DownloaderRegistry().apply {
            add(get<HttpDownloader>())
            add(get<HLSDownloader>())
            add(get<YouTubeDownloader>())
            add(get<TorrentDownloader>())
        }
    }
    single {
        val definedPaths = get<DefinedPaths>()
        DownloadManager(
            get(),
            get(),
            get(),
            get(),
            get(),
            get<DownloadFoldersRegistry>().registerAndGet(
                definedPaths.downloadDataDir
            ),
            finishFile = { file ->
                // the updates of the app are checked by the app, which starts them by itself
                val isUpdate = file.startsWith(definedPaths.updateDownloadLocation.toFile())
                if (!isUpdate) InternetFileMark.putOn(file)
            },
        )
    }.bind(DownloadManagerMinimalControl::class)
    single {
        ManualDownloadQueue(get(), get())
    }
    single {
        SiteExplorer(get<HttpDownloaderClient>())
    }
    single {
        RemoteZip(get<HttpDownloaderClient>())
    }
    single<IDownloadMonitor> {
        DownloadMonitor(
            downloadManager = get(),
            manualDownloadQueue = get(),
            downloadItemStateFactory = inject(),
        )
    }
}
val downloadSystemModule = module {
    single {
        val definedPaths = get<DefinedPaths>()
        get<DownloadFoldersRegistry>().registerAndGet(definedPaths.categoriesDir)
        CategoryFileStorage(
            file = definedPaths.categoriesFile.toFile(),
            fileSaver = get()
        )
    }.bind<CategoryStorage>()
    single {
        FileIconProviderUsingCategoryIcons(
            get(),
            get(),
            get(),
            get(),
        )
    }.bind<FileIconProvider>()
    single {
        DefaultCategories(
            icons = get(),
            getDefaultDownloadFolder = {
                get<AppSettingsStorage>().defaultDownloadFolder.value
            }
        )
    }
    single {
        DownloadManagerCategoryItemProvider(get())
    }.bind<ICategoryItemProvider>()
    single {
        CategoryManager(
            categoryStorage = get(),
            scope = get(),
            defaultCategoriesFactory = get(),
            categoryItemProvider = get(),
        )
    }

    single {
        DownloadSystem(
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
        )
    }
    single {
        val definedPaths = get<DefinedPaths>()
        val extraDownloadSettingsStorageFolder = get<DownloadFoldersRegistry>().registerAndGet(
            definedPaths.extraDownloadSettings
        )
        ExtraDownloadSettingsStorage(
            extraDownloadSettingsStorageFolder,
            get(),
            DesktopExtraDownloadItemSettings
        )
    }.bind<IExtraDownloadSettingsStorage<*>>()
    single {
        val definedPaths = get<DefinedPaths>()
        val extraQueueSettingsStorageFolder = get<DownloadFoldersRegistry>().registerAndGet(
            definedPaths.extraQueueSettings
        )
        ExtraQueueSettingsStorage(
            extraQueueSettingsStorageFolder,
            get(),
            DesktopExtraQueueSettings
        )
    }.apply {
        bind<IExtraQueueSettingsStorage<*>>()
    }
    single<OnDownloadCompletionActionProvider> {
        DesktopOnDownloadCompletionActionProvider(get(), get(), get())
    }
    single {
        DownloadToolsStorage(
            kotlinxSerializationDataStore(
                get<DesktopDefinedPaths>().downloadToolsFile.toFile(),
                get(),
                ::DownloadToolsSettings,
            )
        )
    }
    single {
        val koin = getKoin()
        AntivirusGuard(
            settings = get<DownloadToolsStorage>().settings,
            scanner = AntivirusScanner(),
            scope = get(),
            // the download system needs this guard to be created
            findFile = { koin.get<DownloadSystem>().getDownloadFile(it) },
        )
    }
    single {
        val categoryManager = get<CategoryManager>()
        ClipboardWatcher(
            isEnabled = get<DownloadToolsStorage>().isClipboardWatched,
            isWantedFile = { name ->
                categoryManager.getCategories().any { it.hasFileTypes && it.acceptFileName(name) }
            },
        )
    }
    single<OnQueueCompletionActionProvider> {
        DesktopOnQueueEventActionProvider(get(), get(), get())
    }
    single {
        OnDownloadCompletionActionRunner(
            downloadManagerMinimalControl = get(),
            scope = get(),
            onDownloadCompletionActionProvider = get(),
        )
    }
    single {
        OnQueueEventActionRunner(
            queueManager = get(),
            scope = get(),
            onQueueCompletionActionProvider = get(),
        )
    }
}
val coroutineModule = module {
    single {
        CoroutineScope(SupervisorJob())
    }
}
val jsonModule = module {
    single {
        val downloaderRegistry: DownloaderRegistry by inject()
        Json {
            this.encodeDefaults = true
            this.prettyPrint = true
            this.ignoreUnknownKeys = true
            this.serializersModule = SerializersModule {
                polymorphic(IDownloadItem::class) {
                    downloaderRegistry.getAll().forEach {
                        subclass(it.downloadItemClass, it.downloadItemSerializer)
                    }
                    defaultDeserializer {
                        HttpDownloadItem.serializer()
                    }
                }
                polymorphic(IDownloadCredentials::class) {
                    downloaderRegistry.getAll().forEach {
                        subclass(it.downloadCredentialsClass, it.downloadCredentialsSerializer)
                    }
                    defaultDeserializer {
                        HttpDownloadCredentials.serializer()
                    }
                }
                // TODO remove this later
                polymorphic(IDownloadCredentialsFromIntegration::class) {
                    subclass(
                        HttpDownloadCredentialsFromIntegration::class,
                        HttpDownloadCredentialsFromIntegration.serializer()
                    )
                    subclass(
                        HLSDownloadCredentialsFromIntegration::class,
                        HLSDownloadCredentialsFromIntegration.serializer()
                    )
                    defaultDeserializer {
                        HttpDownloadCredentialsFromIntegration.serializer()
                    }
                }
            }
        }
    }
}
val integrationModule = module {
    single<IntegrationHandler> {
        IntegrationHandlerImp()
    }
    single {
        Integration(get(), get(), get())
    }
}
val updaterModule = module {
    single {
        val definedPaths = get<DefinedPaths>()
        UpdateDownloadLocationProvider {
            definedPaths.updateDownloadLocation.toFile()
        }
    }
    single<UpdateApplier> {
        val definedPaths = get<DefinedPaths>()
        definedPaths.updateDownloadLocation
        DesktopDirectLinkUpdateApplier(
            installationFolder = AppInfo.installationFolder,
            updateFolder = definedPaths.updateDir.toString(),
            logDir = definedPaths.logDir.toString(),
            appName = AppInfo.name,
            updatePreparer = UpdateDownloaderViaDownloadSystem(
                get(),
                get(),
            ),
        )
    }
    single<UpdateChecker> {
        GithubUpdateChecker(
            AppVersion.get(),
            githubApi = GithubApi(
                owner = SharedConstants.projectGithubOwner,
                repo = SharedConstants.projectGithubRepo,
                client = get<YouTubeProxy>()
                    .applyTo(OkHttpClient.Builder())
                    .dns(get<AppDns>())
                    .build()
            )
        )
    }
    single {
        UpdateManager(
            updateChecker = get(),
            updateApplier = get(),
        )
    }
    single {
        val downloadMonitor = get<IDownloadMonitor>()
        val queueManager = get<QueueManager>()
        val antivirusGuard = get<AntivirusGuard>()
        RestartMoment {
            downloadMonitor.activeDownloadCount.value > 0
                    || queueManager.queues.value.any { it.isQueueActive }
                    || antivirusGuard.isScanning
        }
    }
    single {
        val restartMoment = get<RestartMoment>()
        AutomaticUpdater(
            updateManager = get(),
            isEnabled = get<AppSettingsStorage>().automaticUpdates,
            history = FileUpdateHistory(get<DefinedPaths>().updateHistoryFile.toFile()),
            canRestartNow = restartMoment::canRestartUnseen,
        )
    }
}
val startUpModule = module {
    single {
        Startup.getStartUpManagerForDesktop(
            name = AppInfo.displayName,
            path = AppInfo.mainExeFile,
            args = listOf(AppArguments.Args.BACKGROUND),
            packageName = AppInfo.packageName,
        )
    }.apply {
        bind<AbstractStartupManager>()
    }
}
val nativeMessagingModule = module {
    single<NativeMessaging> {
        NativeMessaging.getDefault(get())
    }
}
val browserExtensionModule = module {
    single {
        BrowserExtension(
            files = BrowserExtensionFiles.packagedWithTheApp(AppInfo.definedPaths.browserExtensionDir.toFile()),
            integrations = SharedConstants.browserIntegrations,
            guideShownFile = AppInfo.definedPaths.browserExtensionGuideShownFile.toFile(),
        )
    }
}

val appModule = module {
    includes(downloaderModule)
    includes(youTubeModule)
    includes(torrentModule)
    includes(downloadSystemModule)
    includes(coroutineModule)
    includes(jsonModule)
    includes(integrationModule)
    includes(updaterModule)
    includes(startUpModule)
    includes(nativeMessagingModule)
    includes(browserExtensionModule)
    single {
        AppInfo.definedPaths
    }.bind<DefinedPaths>()
    single {
        AppRepository(
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
        )
    }.apply {
        bind<BaseAppRepository>()
        bind<SizeAndSpeedUnitProvider>()
    }
    single {
        ThemeManager(get(), get(), get())
    }
    single {
        FontManager(get())
    }
    single {
        LanguageManager(
            get(),
            LanguageSourceProvider(
                DatloadLanguageResources.defaultLanguageResource,
                DatloadLanguageResources.languages,
            )
        )
    }
    single {
        MyIcons
    }.apply {
        bind<IMyIcons>()
        bind<IIconResolver>()
    }
    single {
        val definedPaths = get<DefinedPaths>()
        ProxyDatastoreStorage(
            kotlinxSerializationDataStore(
                definedPaths.proxySettingsFile.toFile(),
                get(),
                ProxyData::default,
            )
        )
    }.bind<IProxyStorage>()
    single {
        val definedPaths = get<DefinedPaths>()
        AppSettingsStorage(
            createSchemaBasedDatastore(
                definedPaths.appSettingsFile.toFile(),
                get(),
                DesktopSettingsSchema,
            )
        )
    }.apply {
        bind<BaseAppSettingsStorage>()
        bind<LanguageStorage>()
        bind<ThemeSettingsStorage>()
        bind<INotificationSettingsStorage>()
    }
    single {
        val definedPaths = get<DesktopDefinedPaths>()
        PageStatesStorage(
            kotlinxSerializationDataStore(
                definedPaths.pageStatesStorageFile.toFile(),
                get(),
                PageStatesModel::default,
            )
        )
    }
    single {
        val lifecycle = LifecycleRegistry(
            Lifecycle.State.RESUMED
        )
        val context = DefaultComponentContext(lifecycle)
        runBlocking {
            withContext(Dispatchers.Main) {
                AppComponent(context)
            }
        }
    }.apply {
        bind<DesktopDownloadDialogManager>()
        bind<DesktopAddDownloadDialogManager>()
        bind<DesktopCategoryDialogManager>()
        bind<EditDownloadDialogManager>()
        bind<FileChecksumDialogManager>()
        bind<QueuePageManager>()
        bind<NotificationSender>()
        bind<DownloadItemOpener>()
        bind<PerHostSettingsPageManager>()
        bind<PowerActionManager>()
        bind<SettingsPageManager>()
    }
    single {
        RemovedDownloadsFromDiskTracker(
            get(), get(), get(),
        )
    }
    single {
        val definedPaths = get<DefinedPaths>()
        PreviousVersion(
            systemPath = definedPaths.systemDir.toFile(),
            currentVersion = AppInfo.version,
        )
    }
    single {
        AppVersionTracker(
            previousVersion = {
                // it MUST be booted first
                get<PreviousVersion>().get()
            },
            currentVersion = AppInfo.version,
        )
    }

    single {
        val appSettingsStorage: AppSettingsStorage = get()
        AppSSLFactoryProvider(
            ignoreSSLCertificates = appSettingsStorage.ignoreSSLCertificates
        )
    }
    single {
        val appSettingsStorage: AppSettingsStorage = get()
        AppHostNameVerifier(
            delegateHostnameVerifier = OkHostnameVerifier,
            ignoreHostNameVerification = appSettingsStorage.ignoreSSLCertificates
        )
    }
    single {
        val definedPaths = get<DefinedPaths>()
        DNSStorage(
            kotlinxSerializationDataStore(
                definedPaths.dnsSettingsFile.toFile(),
                get(),
                ::DnsSettings
            )
        )
    }.apply {
        bind<IDNSSettingsStorage>()
        bind<DnsOptionProvider>()
    }
    single {
        DataQuotaStorage(
            kotlinxSerializationDataStore(
                get<DefinedPaths>().dataQuotaFile.toFile(),
                get(),
                ::DataQuota,
            )
        )
    }
    single {
        DataQuotaGuard(
            quota = get<DataQuotaStorage>().quota,
            downloads = DownloadSystemQuotaDownloads(get()),
            scope = get(),
        )
    }
    single<OkHttpClient>(BaseOKHttpClientQualifier) {
        val appSSLFactoryProvider: AppSSLFactoryProvider = get()
        val appHostNameVerifier: AppHostNameVerifier = get()
        OkHttpClient
            .Builder()
            .dispatcher(Dispatcher().apply {
                //bypass limit on concurrent connections!
                maxRequests = Int.MAX_VALUE
                maxRequestsPerHost = Int.MAX_VALUE
            })
            .sslSocketFactory(
                appSSLFactoryProvider.createSSLSocketFactory(),
                appSSLFactoryProvider.trustManager,
            )
            .hostnameVerifier(appHostNameVerifier)
            .build()
    }
    single<AppDns> {
        AppDns(get<OkHttpClient>(BaseOKHttpClientQualifier), get())
    }
    single<OkHttpClient> {
        val baseClient = get<OkHttpClient>(BaseOKHttpClientQualifier)
        val appDns: AppDns = get()
        baseClient.newBuilder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .dns(appDns)
            .build()
    }
    single {
        KeepAwakeManager(
            platformKeepAwake(),
            get(),
            get(),
        )
    }
    single<SystemUsageMonitor> {
        platformSystemUsageMonitor()
    }
    single<IApplicationBackgroundTracker> {
        platformApplicationBackgroundTracker()
    }
    single<IPerHostSettingsStorage> {
        val definedPaths = get<DefinedPaths>()
        PerHostSettingsDatastoreStorage(
            kotlinxSerializationDataStore<List<PerHostSettingsItem>>(
                definedPaths.perHostSettingsFile.toFile(),
                get(),
                ::emptyList,
            )
        )
    }
    single {
        DownloadErrorMapperRegistryFactory().createRegistry(
            platformMappers = listOf(YouTubeDownloadErrorMapper, TorrentDownloadErrorMapper)
        )
    }
    single<IFailedDownloadErrorStorage> {
        FailedDownloadErrorStorageInMemory()
    }
    single {
        FailedDownloads(
            get(),
            get(),
            get(),
            get(),
        )
    }
    single<ISelectQueueStorage> {
        val definedPaths = get<DesktopDefinedPaths>()
        SelectQueueStorage(
            kotlinxSerializationDataStore<SelectQueueSettings>(
                definedPaths.selectQueueSettingsFile.toFile(),
                get(),
                ::SelectQueueSettings,
            )
        )
    }
    single {
        PerHostSettingsManager(get())
    }
    single { NotificationManager() }

    single {
        val definedPaths = get<DesktopDefinedPaths>()
        CustomRenderApi(definedPaths.renderApiFile)
    }
}


object Di : KoinComponent {
    fun boot() {
        startKoin {
            modules(appModule)
        }
    }
}
