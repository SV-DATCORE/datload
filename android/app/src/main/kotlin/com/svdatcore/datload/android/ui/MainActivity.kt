package com.svdatcore.datload.android.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.svdatcore.datload.UpdateManager
import com.svdatcore.datload.automatic.UpdateReminder
import com.svdatcore.datload.android.pages.onboarding.permissions.PermissionManager
import com.svdatcore.datload.android.util.activity.DatloadActivity
import com.svdatcore.datload.android.util.activity.RetainedComponentContainer
import com.svdatcore.datload.android.util.pagemanager.AndroidDownloadErrorPageManager
import com.svdatcore.datload.shared.downloaderinui.DownloaderInUiRegistry
import com.svdatcore.datload.shared.util.DownloadItemOpener
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.FileIconProvider
import com.svdatcore.datload.shared.util.category.CategoryManager
import com.svdatcore.datload.shared.util.category.DefaultCategories
import com.svdatcore.core.downloader.queue.QueueManager
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.koin.core.component.inject

class MainActivity : DatloadActivity() {

    private val downloadItemOpener: DownloadItemOpener by inject()
    private val downloadSystem: DownloadSystem by inject()
    private val categoryManager: CategoryManager by inject()
    private val queueManager: QueueManager by inject()
    private val defaultCategories: DefaultCategories by inject()
    private val fileIconProvider: FileIconProvider by inject()
    private val downloaderInUiRegistry: DownloaderInUiRegistry by inject()
    private val json: Json by inject()
    private val updateManager: UpdateManager by inject()
    private val updateReminder: UpdateReminder by inject()
    private val permissionManager: PermissionManager by inject()
    val retainedComponentContainer by lazy {
        myRetainedComponent {
            // make sure to not pass any activity to retained component
            val downloadErrorPageManager = AndroidDownloadErrorPageManager(
                openIntent = {
                    sendEffect(RetainedComponentContainer.Effects.StartActivity(it))
                },
                json = json,
                context = applicationContext,
            )
            MainComponent(
                ctx = it,
                context = applicationContext,
                downloadItemOpener = downloadItemOpener,
                downloadSystem = downloadSystem,
                categoryManager = categoryManager,
                queueManager = queueManager,
                defaultCategories = defaultCategories,
                fileIconProvider = fileIconProvider,
                json = json,
                downloaderInUiRegistry = downloaderInUiRegistry,
                perHostSettingsManager = perHostSettingsManager,
                applicationScope = applicationScope,
                appRepository = appRepository,
                updateManager = updateManager,
                permissionManager = permissionManager,
                languageManager = languageManager,
                themeManager = themeManager,
                datloadAppManager = datloadAppManager,
                onBoardingStorage = onBoardingStorage,
                homePageStorage = homePageStorage,
                downloadErrorDialogManager = downloadErrorPageManager,
            )
        }
    }

    override fun onStart() {
        super.onStart()
        // the first screens of a new installation must not be interrupted
        if (onBoardingStorage.initialSetupPassed.value) {
            applicationScope.launch { updateReminder.proposeNewVersion() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setDatloadContent {
            MainContent(
                mainComponent = retainedComponentContainer.component,
            )
        }
    }

    override fun handleIntent(intent: Intent) {
        if (intent.action == ACTION_REVEAL_DOWNLOAD_IN_LIST) {
            val downloadId = intent.getLongExtra(DOWNLOAD_ID_KEY, -1)
                .takeIf { it >= 0 } ?: return
            retainedComponentContainer.component.revealDownload(downloadId)
        }
    }

    companion object {
        private const val DOWNLOAD_ID_KEY = "downloadId"
        private const val ACTION_REVEAL_DOWNLOAD_IN_LIST = "revealDownloadList"
        fun createRevelDownloadIntent(
            context: Context,
            downloadId: Long,
        ): Intent {
            return Intent(context, MainActivity::class.java).apply {
                action = ACTION_REVEAL_DOWNLOAD_IN_LIST
                putExtra(DOWNLOAD_ID_KEY, downloadId)
            }
        }
    }
}
