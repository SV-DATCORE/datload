package com.svdatcore.datload.android.di

import AndroidDirectLinkUpdateApplier
import android.app.Application
import android.content.Context
import com.svdatcore.datload.github.GithubApi
import com.svdatcore.datload.UpdateDownloadLocationProvider
import com.svdatcore.datload.UpdateManager
import com.svdatcore.datload.automatic.FileUpdateHistory
import com.svdatcore.datload.automatic.UpdateReminder
import com.svdatcore.datload.android.DatloadApp
import com.svdatcore.datload.android.pages.home.HomePageStateToPersist
import com.svdatcore.datload.android.pages.onboarding.permissions.DatloadPermissions
import com.svdatcore.datload.android.pages.onboarding.permissions.PermissionManager
import com.svdatcore.datload.android.receiver.StartOnBootBroadcastReceiver
import com.svdatcore.datload.android.repository.AppRepository
import com.svdatcore.datload.android.storage.AndroidExtraDownloadItemSettings
import com.svdatcore.datload.android.storage.AndroidExtraQueueSettings
import com.svdatcore.datload.android.storage.AndroidOnBoardingStorage
import com.svdatcore.datload.android.storage.AppSettingsStorage
import com.svdatcore.datload.android.storage.BrowserBookmarksStorage
import com.svdatcore.datload.android.storage.HomePageStorage
import com.svdatcore.datload.android.storage.OnBoardingData
import com.svdatcore.datload.android.util.DatloadAppManager
import com.svdatcore.datload.android.util.DatloadServiceNotificationManager
import com.svdatcore.datload.android.util.AndroidDefinedPaths
import com.svdatcore.datload.android.util.AndroidDownloadItemOpener
import com.svdatcore.datload.android.util.AppInfo
import com.svdatcore.datload.shared.util.SharedConstants
import com.svdatcore.datload.shared.ui.theme.ThemeManager
import com.svdatcore.core.downloader.queue.QueueManager
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.theme.ISystemThemeDetector
import com.svdatcore.core.downloader.DownloadManagerMinimalControl
import com.svdatcore.core.downloader.DownloadSettings
import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.core.downloader.connection.MultiProtocolDownloaderClient
import com.svdatcore.core.downloader.connection.OkHttpHttpDownloaderClient
import com.svdatcore.core.downloader.connection.ftp.FtpDownloaderClient
import com.svdatcore.core.downloader.db.*
import com.svdatcore.core.downloader.monitor.DownloadMonitor
import com.svdatcore.core.downloader.utils.IDiskStat
import com.svdatcore.datload.resources.DatloadLanguageResources
import com.svdatcore.datload.shared.IApplicationBackgroundTracker
import com.svdatcore.datload.shared.downloaderinui.DownloaderInUiRegistry
import com.svdatcore.datload.shared.downloaderinui.hls.HLSDownloaderInUi
import com.svdatcore.datload.shared.downloaderinui.http.HttpDownloaderInUi
import com.svdatcore.datload.shared.platformApplicationBackgroundTracker
import com.svdatcore.datload.shared.repository.BaseAppRepository
import com.svdatcore.datload.shared.storage.appsettings.BaseAppSettingsStorage
import com.svdatcore.datload.shared.storage.DnsSettings
import com.svdatcore.datload.shared.storage.ExtraDownloadSettingsStorage
import com.svdatcore.datload.shared.storage.ExtraQueueSettingsStorage
import com.svdatcore.datload.shared.storage.IDNSSettingsStorage
import com.svdatcore.datload.shared.storage.IExtraDownloadSettingsStorage
import com.svdatcore.datload.shared.storage.IExtraQueueSettingsStorage
import com.svdatcore.datload.shared.storage.ILastSavedLocationsStorage
import com.svdatcore.datload.shared.storage.ISelectQueueStorage
import com.svdatcore.datload.shared.storage.PerHostSettingsDatastoreStorage
import com.svdatcore.datload.shared.storage.ProxyDatastoreStorage
import com.svdatcore.datload.shared.storage.SelectQueueSettings
import com.svdatcore.datload.shared.storage.appsettings.PlatformAppSettingsSchema
import com.svdatcore.datload.shared.storage.impl.DNSStorage
import com.svdatcore.datload.shared.storage.impl.LastSavedLocationStorage
import com.svdatcore.datload.shared.storage.impl.SelectQueueStorage
import com.svdatcore.datload.shared.ui.theme.ThemeSettingsStorage
import com.svdatcore.datload.shared.ui.widget.NotificationManager
import com.svdatcore.datload.shared.updater.UpdateDownloaderViaDownloadSystem
import com.svdatcore.datload.shared.util.AndroidDiskStat
import com.svdatcore.datload.shared.util.AndroidSystemThemeDetector
import com.svdatcore.datload.shared.util.AppVersion
import com.svdatcore.datload.shared.util.DefinedPaths
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import com.svdatcore.datload.shared.util.UserAgentProviderFromSettings
import com.svdatcore.datload.shared.util.*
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
import com.svdatcore.datload.shared.util.dns.DnsOptionProvider
import com.svdatcore.datload.shared.torrent.di.torrentModule
import com.svdatcore.datload.shared.torrent.download.TorrentDownloader
import com.svdatcore.datload.shared.torrent.ui.TorrentDownloadErrorMapper
import com.svdatcore.datload.shared.torrent.ui.TorrentDownloaderInUi
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapperRegistryFactory
import com.svdatcore.datload.shared.util.downloaderror.faileddownloads.FailedDownloadErrorStorageInMemory
import com.svdatcore.datload.shared.util.downloaderror.faileddownloads.FailedDownloads
import com.svdatcore.datload.shared.util.downloaderror.faileddownloads.IFailedDownloadErrorStorage
import com.svdatcore.datload.shared.util.keepawake.KeepAwakeManager
import com.svdatcore.datload.shared.util.keepawake.platformKeepAwake
import com.svdatcore.datload.shared.util.notification.INotificationSettingsStorage
import com.svdatcore.datload.shared.util.ondownloadcompletion.NoOpOnDownloadCompletionActionProvider
import com.svdatcore.datload.shared.util.ondownloadcompletion.OnDownloadCompletionActionProvider
import com.svdatcore.datload.shared.util.ondownloadcompletion.OnDownloadCompletionActionRunner
import com.svdatcore.datload.shared.util.onqueuecompletion.NoopOnQueueCompletionActionProvider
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
import com.svdatcore.datload.shared.util.systemusage.SystemUsageMonitor
import com.svdatcore.datload.shared.util.systemusage.platformSystemUsageMonitor
import com.svdatcore.core.downloader.DownloaderRegistry
import com.svdatcore.core.downloader.connection.UserAgentProvider
import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.NoopSystemProxySelectorProvider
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
        AndroidDiskStat()
    }
    single<ISystemThemeDetector> {
        AndroidSystemThemeDetector(get())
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
    single<SystemProxySelectorProvider> {
        NoopSystemProxySelectorProvider()
    }
    single<AutoConfigurableProxyProvider> {
        AutoConfigurableProxyProvider.NoOp()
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
            add(get<TorrentDownloaderInUi>())
            add(get<HttpDownloaderInUi>())
            add(get<HLSDownloaderInUi>())
        }
    }.bind<DownloadItemStateFactory<IDownloadItem, DownloadJob>>()
    single {
        DownloaderRegistry().apply {
            add(get<HttpDownloader>())
            add(get<HLSDownloader>())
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
            )
        )
    }.bind(DownloadManagerMinimalControl::class)
    single {
        ManualDownloadQueue(get(), get())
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
                get<BaseAppSettingsStorage>().defaultDownloadFolder.value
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
            AndroidExtraDownloadItemSettings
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
            AndroidExtraQueueSettings
        )
    }.apply {
        bind<IExtraQueueSettingsStorage<*>>()
    }
    single<OnDownloadCompletionActionProvider> {
        NoOpOnDownloadCompletionActionProvider()
    }
    single<OnQueueCompletionActionProvider> {
        NoopOnQueueCompletionActionProvider()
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
    single {
        PermissionManager(
            DatloadPermissions.importantPermissions,
            get(),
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
            }
        }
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
        AndroidDirectLinkUpdateApplier(
            updateDownloader = UpdateDownloaderViaDownloadSystem(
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
                client = OkHttpClient
                    .Builder()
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
        val appSettings = get<AppSettingsStorage>()
        UpdateReminder(
            updateManager = get(),
            isEnabled = { appSettings.automaticUpdates.value },
            history = FileUpdateHistory(get<DefinedPaths>().updateHistoryFile.toFile()),
        )
    }
}
val startUpModule = module {
    single {
        Startup.getStartUpManager(get(), StartOnBootBroadcastReceiver::class.java)
    }.apply {
        bind<AbstractStartupManager>()
    }
}

fun getAppModule(context: DatloadApp) = module {
    includes(downloaderModule)
    includes(torrentModule)
    includes(downloadSystemModule)
    includes(coroutineModule)
    includes(jsonModule)
    includes(updaterModule)
    includes(startUpModule)
    single {
        AppInfo.definedPaths
    }.apply {
        bind<DefinedPaths>()
        bind<AndroidDefinedPaths>()
    }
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
        )
    }.apply {
        bind<BaseAppRepository>()
        bind<SizeAndSpeedUnitProvider>()
    }
    single {
        ThemeManager(get(), get(), get())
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
                PlatformAppSettingsSchema,
            )
        )
    }.apply {
        bind<BaseAppSettingsStorage>()
        bind<LanguageStorage>()
        bind<ThemeSettingsStorage>()
        bind<INotificationSettingsStorage>()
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
            currentVersion = AppVersion.get(),
        )
    }
    single {
        AppVersionTracker(
            previousVersion = {
                // it MUST be booted first
                get<PreviousVersion>().get()
            },
            currentVersion = AppVersion.get(),
        )
    }

    single {
        val appSettingsStorage: BaseAppSettingsStorage = get()
        AppSSLFactoryProvider(
            ignoreSSLCertificates = appSettingsStorage.ignoreSSLCertificates
        )
    }
    single {
        val appSettingsStorage: BaseAppSettingsStorage = get()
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
    single<ILastSavedLocationsStorage> {
        val definedPaths = get<AndroidDefinedPaths>()
        LastSavedLocationStorage(
            kotlinxSerializationDataStore<List<String>>(
                definedPaths.lastSavedLocationFile.toFile(),
                get(),
                ::emptyList,
            )
        )
    }
    single<ISelectQueueStorage> {
        val definedPaths = get<AndroidDefinedPaths>()
        SelectQueueStorage(
            kotlinxSerializationDataStore<SelectQueueSettings>(
                definedPaths.selectQueueSettingsFile.toFile(),
                get(),
                ::SelectQueueSettings,
            )
        )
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
        PerHostSettingsManager(get())
    }
    single {
        DownloadErrorMapperRegistryFactory().createRegistry(
            platformMappers = listOf(TorrentDownloadErrorMapper)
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
    single { context }.apply {
        bind<DatloadApp>()
        bind<Application>()
        bind<Context>()
    }
    single {
        DatloadAppManager(get(), get(), get(), get(), get(), get(), get())
    }
    single {
        DatloadServiceNotificationManager(get(), get(), get(), get(), get(), get())
    }
    single {
        AndroidDownloadItemOpener(get())
    }.apply {
        bind<DownloadItemOpener>()
    }
    single { NotificationManager() }
    single {
        val paths = get<AndroidDefinedPaths>()
        AndroidOnBoardingStorage(
            kotlinxSerializationDataStore(
                paths.onboardingFile.toFile(),
                get(),
                ::OnBoardingData,
            )
        )
    }
    single {
        val paths = get<AndroidDefinedPaths>()
        HomePageStorage(
            kotlinxSerializationDataStore(
                paths.homePageFile.toFile(),
                get(),
                ::HomePageStateToPersist,
            )
        )
    }
    single {
        val paths = get<AndroidDefinedPaths>()
        BrowserBookmarksStorage(
            kotlinxSerializationDataStore(
                paths.browserBookmarksFile.toFile(),
                get(),
                ::emptyList,
            )
        )
    }
}


object Di : KoinComponent {
    fun boot(applicationContext: DatloadApp) {
        startKoin {
            modules(getAppModule(applicationContext))
        }
    }
}
