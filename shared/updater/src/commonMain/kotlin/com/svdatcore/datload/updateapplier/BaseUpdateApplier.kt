package com.svdatcore.datload.updateapplier

import com.svdatcore.datload.updatechecker.UpdateInfo
import com.svdatcore.datload.updatechecker.UpdateSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

abstract class BaseUpdateApplier : UpdateApplier {
    /** The user and the automatic update can want the same file: the second one waits, then finds it ready. */
    private val oneAtATime = Mutex()
    private var isAppAboutToStop = false

    /**
     * true when the installer is about to stop the app: the user must not start a second one in the meantime.
     * otherwise the app stays open, and the user can try again after a refusal
     */
    protected open val installationStopsTheApp: Boolean = true

    abstract override fun updateSupported(): Boolean

    abstract fun getUpdatePreparer(): UpdatePreparer

    override suspend fun applyUpdate(updateInfo: UpdateInfo) {
        prepareUpdate(updateInfo)?.install(AfterUpdate.OpenWindow)
    }

    override suspend fun prepareUpdate(updateInfo: UpdateInfo): ReadyUpdate? {
        if (!updateSupported()) return null
        validateAppStateOnApplyUpdate()
        val preparedUpdate = oneAtATime.withLock {
            if (isAppAboutToStop) return null
            getUpdatePreparer().prepareUpdate(getBestDownloadSource(updateInfo))
        }
        return object : ReadyUpdate {
            override val version = updateInfo.version
            override suspend fun install(afterUpdate: AfterUpdate, canStopApp: () -> Boolean) =
                install(preparedUpdate, afterUpdate, canStopApp)
        }.takeIf { preparedUpdate.isValid() }
    }

    private suspend fun install(
        preparedUpdate: UpdatePreparer.PreparedUpdate,
        afterUpdate: AfterUpdate,
        canStopApp: () -> Boolean,
    ): InstallationResult = oneAtATime.withLock {
        if (isAppAboutToStop || !preparedUpdate.isValid()) return@withLock InstallationResult.Impossible
        // once it is started only canStopApp can call it back
        withContext(NonCancellable + Dispatchers.IO) {
            val isStarted = try {
                getUpdateInstaller(preparedUpdate).installUpdate(afterUpdate, canStopApp)
            } catch (e: Exception) {
                throw RuntimeException(
                    buildString {
                        appendLine("can't start installation")
                        e.localizedMessage?.let(this::append)
                    },
                    e,
                )
            }
            isAppAboutToStop = isStarted && installationStopsTheApp
            if (isStarted) InstallationResult.Started else InstallationResult.Postponed
        }
    }

    protected fun extension(name: String): String {
        return name.substringAfterLast('.', "")
    }

    override suspend fun cleanup() {
        getUpdatePreparer().disposeAllUpdates()
    }

    abstract fun getBestDownloadSource(updateInfo: UpdateInfo): UpdateSource
    abstract fun getUpdateInstaller(preparedUpdate: UpdatePreparer.PreparedUpdate): UpdateInstaller
    open fun validateAppStateOnApplyUpdate() {}
}
