package com.svdatcore.datload.android.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.Toast
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.ContextCompat
import com.svdatcore.datload.UpdateDownloadLocationProvider
import com.svdatcore.datload.android.pages.onboarding.permissions.PermissionManager
import com.svdatcore.datload.android.service.DownloadSystemService
import com.svdatcore.datload.android.service.KeepAliveServiceReason
import com.svdatcore.datload.android.storage.AppSettingsStorage
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ApplicationBackgroundTracker
import com.svdatcore.datload.shared.pagemanager.NotificationSender
import com.svdatcore.datload.shared.ui.widget.MessageDialogType
import com.svdatcore.datload.shared.ui.widget.NotificationManager
import com.svdatcore.datload.shared.ui.widget.NotificationType
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.category.CategorySelectionMode
import com.svdatcore.datload.shared.util.keepawake.KeepAwakeManager
import com.svdatcore.datload.shared.util.notification.platformNotificationSound
import com.svdatcore.datload.shared.util.quota.DataQuotaGuard
import com.svdatcore.datload.shared.util.quota.notifyWith
import com.svdatcore.core.downloader.DownloadManagerEvents
import com.svdatcore.core.downloader.NewDownloadItemProps
import com.svdatcore.core.downloader.downloaditem.EmptyContext
import com.svdatcore.core.downloader.downloaditem.contexts.ResumedBy
import com.svdatcore.core.downloader.downloaditem.contexts.User
import com.svdatcore.core.downloader.queue.DefaultQueueInfo
import com.svdatcore.core.downloader.queue.activeQueuesFlow
import com.svdatcore.core.downloader.queue.queueModelsFlow
import com.svdatcore.core.util.AppVersionTracker
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.coroutines.launchWithDeferred
import com.svdatcore.core.util.guardedEntry
import com.svdatcore.core.util.suspendGuardedEntry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.*
import kotlin.system.exitProcess
import kotlin.time.Duration.Companion.seconds

class DatloadAppManager(
    private val context: Context,
    private val scope: CoroutineScope,
    val downloadSystem: DownloadSystem,
    val keepAwakeManager: KeepAwakeManager,
    val permissionManager: PermissionManager,
    val notificationManager: NotificationManager,
    val serviceNotificationManager: DatloadServiceNotificationManager,
    private val appSettingsStorage: AppSettingsStorage,
) : KoinComponent, NotificationSender {
    private val appVersionTracker: AppVersionTracker by inject()
    private val updateDownloadLocationProvider: UpdateDownloadLocationProvider by inject()
    private val dataQuotaGuard: DataQuotaGuard by inject()
    private var booted = guardedEntry()
    private var downloadSystemBooted = suspendGuardedEntry()

    fun boot() {
        booted.action {
            registerAsFallbackNotification()
        }
    }

    fun canStartDownloadEngine(): Boolean {
        return permissionManager.isReady()
    }

    fun isDownloadSystemBooted(): Boolean {
        return downloadSystemBooted.isDone()
    }

    fun isBackgroundServiceRunning(): Boolean {
        return DownloadSystemService.isServiceRunning()
    }

    suspend fun startDownloadSystem() {
        downloadSystemBooted.action {
            downloadSystem.boot()
            dataQuotaGuard.notifyWith(this, scope)
            dataQuotaGuard.boot()
            keepAwakeManager.boot()
            registerReceivers()
            registerDownloadEventNotifications()
            scope.launch { removeInstalledUpdates() }
        }
    }

    /**
     * Each update that was installed leaves its file, of about 60 MB, in the private folder of the app.
     */
    private suspend fun removeInstalledUpdates() {
        if (!appVersionTracker.isUpgraded()) return
        runCatching {
            val updatesFolder = updateDownloadLocationProvider.getSaveLocation().path
            downloadSystem.getDownloadItemsBy { it.folder == updatesFolder }.forEach {
                downloadSystem.removeDownload(it.id, alsoRemoveFile = true, EmptyContext)
            }
        }.onFailure {
            it.printStackTrace()
        }
    }

    private var shouldShowToastsNotifications = MutableStateFlow(true)
    fun setNotificationsHandledInUi(shownInUi: Boolean) {
        shouldShowToastsNotifications.value = !shownInUi
    }

    private fun registerAsFallbackNotification(): () -> Unit {
        val context = context
        var lastNotificationSound = 0L
        val job = scope.headlessComposeRuntime {
            val scope = rememberCoroutineScope()
            val notifications by notificationManager.activeNotificationList.collectAsState()
            val shouldShowNotifications by shouldShowToastsNotifications.collectAsState()
            if (!shouldShowNotifications) {
                return@headlessComposeRuntime
            }
            notifications
                .firstOrNull()?.let { notification ->
                    DisposableEffect(notification) {
                        val title = notification.title.getString()
                        val description = notification.description.getString()
                        val iconText = when (notification.notificationType) {
                            NotificationType.Error -> "❌"
                            NotificationType.Info -> "ℹ\uFE0F"
                            is NotificationType.Loading -> "⏳"
                            NotificationType.Success -> "✔\uFE0F"
                            NotificationType.Warning -> "⚠\uFE0F"
                        }
                        val fullTitle = "$iconText $title - $description"
                        val toastJob = scope.launch(Dispatchers.Main) {
                            val toast = Toast.makeText(
                                context,
                                fullTitle,
                                Toast.LENGTH_LONG,
                            )
                            val now = System.currentTimeMillis()
                            val sinceLastSoundMillis = now - lastNotificationSound
                            // don't repeatedly play notification!
                            if (sinceLastSoundMillis > 5_000) {
                                runCatching {
                                    platformNotificationSound().play(notification.notificationType)
                                    lastNotificationSound = now
                                }.onFailure {
                                    it.printStackTrace()
                                }
                            }
                            toast.show()
                            currentCoroutineContext().job.invokeOnCompletion {
                                it?.let {
                                    toast.cancel()
                                }
                            }
                        }
                        onDispose {
                            scope.launch(Dispatchers.Main) {
                                toastJob.cancel()
                            }
                        }
                    }
                }
        }
        return { job.cancel() }
    }

    private fun registerDownloadEventNotifications() {
        downloadSystem.downloadEvents.onEach {
            onNewDownloadEvent(it)
        }.launchIn(scope)
    }

    private fun onNewDownloadEvent(it: DownloadManagerEvents) {
        if (it.context[ResumedBy]?.by !is User) {
            //only notify events that is started by user
            return
        }
        if (it is DownloadManagerEvents.OnJobCanceled) {
            val reason = downloadSystem.errorMapperRegistry.getReason(it.e)
            reason?.let { reason ->
                sendNotification(
                    "downloadId=${it.downloadItem.id}",
                    description = it.downloadItem.name.asStringSource(),
                    title = reason.title.asStringSource(),
                    type = NotificationType.Error,
                )
            }
        }
        if (it is DownloadManagerEvents.OnJobCompleted) {
            sendNotification(
                tag = "downloadId=${it.downloadItem.id}",
                description = it.downloadItem.name.asStringSource(),
                title = Res.string.finished.asStringSource(),
                type = NotificationType.Success,
            )
        }
    }

    suspend fun awaitDownloadEngineBoot() {
        downloadSystemBooted.awaitDone()
    }

    private fun registerReceivers(): () -> Unit {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    AndroidConstants.Intents.STOP_ACTION -> {
                        intent
                            .getLongExtra(AndroidConstants.Intents.DOWNLOAD_ID, -1)
                            .takeIf { it > -1 }
                            ?.let {
                                scope.launch {
                                    downloadSystem.manualPause(it)
                                }
                            }
                    }

                    AndroidConstants.Intents.RESUME_ACTION -> {
                        intent
                            .getLongExtra(AndroidConstants.Intents.DOWNLOAD_ID, -1)
                            .takeIf { it > -1 }
                            ?.let {
                                scope.launch {
                                    downloadSystem.userManualResume(it)
                                }
                            }
                    }

                    AndroidConstants.Intents.STOP_ALL_ACTION -> {
                        scope.launch {
                            downloadSystem.stopAnything()
                        }
                    }

                    AndroidConstants.Intents.EXIT_ACTION -> {
                        val job = scope.launch {
                            downloadSystem.stopAnything()
                            stopOurService()
                        }
                        job.invokeOnCompletion {
                            exitProcess(0)
                        }
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter().apply {
                addAction(AndroidConstants.Intents.RESUME_ACTION)
                addAction(AndroidConstants.Intents.STOP_ACTION)
                addAction(AndroidConstants.Intents.STOP_ALL_ACTION)
                addAction(AndroidConstants.Intents.EXIT_ACTION)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        return {
            for (receiver in listOf(receiver)) {
                context.unregisterReceiver(receiver)
            }
        }
    }

    suspend fun startOurService() {
        awaitDownloadEngineBoot()
        val intent = Intent(context, DownloadSystemService::class.java)
        withContext(Dispatchers.Main) {
            ContextCompat.startForegroundService(context, intent)
        }
        DownloadSystemService.awaitStart()
        autoStopService()
    }

    suspend fun stopOurService() {
        awaitDownloadEngineBoot()
        val intent = Intent(context, DownloadSystemService::class.java)
        withContext(Dispatchers.Main) {
            context.stopService(intent)
        }
    }

    fun startNewDownload(
        item: NewDownloadItemProps,
        categoryId: Long?,
    ): Deferred<Long> {
        return scope.launchWithDeferred {
            downloadSystem.addDownload(
                newDownload = item,
                queueId = DefaultQueueInfo.ID,
                categoryId = categoryId,
            ).also {
                downloadSystem.userManualResume(it)
            }
        }
    }

    fun startNewDownloads(
        items: List<NewDownloadItemProps>,
        categorySelectionMode: CategorySelectionMode?,
    ): Deferred<List<Long>> {
        return scope.launchWithDeferred {
            downloadSystem.addDownload(
                newItemsToAdd = items,
                categorySelectionMode = categorySelectionMode,
            ).also {
                it.forEach {
                    downloadSystem.userManualResume(it)
                }
            }
        }
    }

    fun addDownload(
        item: NewDownloadItemProps,
        queueId: Long?,
        categoryId: Long?,
    ): Deferred<Long> {
        return scope.launchWithDeferred {
            downloadSystem.addDownload(
                newDownload = item,
                queueId = queueId,
                categoryId = categoryId,
            )
        }
    }

    fun addDownloads(
        items: List<NewDownloadItemProps>,
        categorySelectionMode: CategorySelectionMode?,
        queueId: Long?,
    ): Deferred<List<Long>> {
        return scope.launchWithDeferred {
            downloadSystem.addDownload(
                newItemsToAdd = items,
                queueId = queueId,
                categorySelectionMode = categorySelectionMode,
            )
        }
    }

    override fun sendDialogNotification(
        title: StringSource,
        description: StringSource,
        type: MessageDialogType
    ) {
        sendNotification(
            title = title,
            description = description,
            type = when (type) {
                MessageDialogType.Info -> NotificationType.Info
                MessageDialogType.Error -> NotificationType.Error
                MessageDialogType.Success -> NotificationType.Success
                MessageDialogType.Warning -> NotificationType.Warning
            },
            tag = UUID.randomUUID(),
        )
    }

    override fun sendNotification(
        tag: Any,
        title: StringSource,
        description: StringSource,
        type: NotificationType
    ) {
        scope.launch {
            notificationManager.showNotification(
                title,
                description,
                delay = 5_000,
                type = type,
            )
        }
    }

    fun bootDownloadSystemAndService(): Boolean {
        if (isDownloadSystemBooted() && isBackgroundServiceRunning()) {
            return true
        }
        if (canStartDownloadEngine()) {
            scope.launch {
                startDownloadSystem()
                if (!isBackgroundServiceRunning()) {
                    startOurService()
                } else if (autoStopServiceJob?.isActive != true) {
                    // the system restarted the service without us
                    autoStopService()
                }
            }
            return true
        }
        return false
    }

    private val mustStayAliveFlow = combine(
        downloadSystem.downloadMonitor.activeDownloadCount,
        downloadSystem.queueManager.activeQueuesFlow(),
        downloadSystem.queueManager.queueModelsFlow(),
        ApplicationBackgroundTracker.isInBackgroundFlow,
    ) { activeDownloads, activeQueues, queueModels, isInBackground ->
        if (activeQueues.isNotEmpty()) {
            return@combine KeepAliveServiceReason.ActiveQueue(activeQueues.map { it.getQueueModel() })
        }
        if (activeDownloads > 0) {
            return@combine KeepAliveServiceReason.ActiveDownloads(activeDownloads)
        }
        val scheduledTimeQueue = queueModels.filter { it.scheduledTimes.enabledStartTime }
        if (scheduledTimeQueue.isNotEmpty()) {
            return@combine KeepAliveServiceReason.ScheduledQueues(scheduledTimeQueue)
        }
        if (!isInBackground) {
            return@combine KeepAliveServiceReason.AppIsInForeground
        }
        return@combine null
    }

    private var autoStopServiceJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun autoStopService() {
        synchronized(this) {
            autoStopServiceJob?.cancel()
            autoStopServiceJob = scope.launch {
                mustStayAliveFlow
                    .distinctUntilChanged()
                    .onEach {
                        serviceNotificationManager.setKeepAliveServiceReason(it)
                    }
                    .flatMapLatest {
                        if (it == null) flow {
                            // let it be null for 10 seconds
                            delay(10.seconds)
                            emit(Unit)
                        }
                        else emptyFlow()
                    }.first()
                stopOurService()
            }
        }
    }
}
