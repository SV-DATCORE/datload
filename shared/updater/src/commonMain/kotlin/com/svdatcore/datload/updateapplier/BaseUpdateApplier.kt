package com.svdatcore.datload.updateapplier

import com.svdatcore.datload.updatechecker.UpdateInfo
import com.svdatcore.datload.updatechecker.UpdateSource

abstract class BaseUpdateApplier : UpdateApplier {
    abstract override fun updateSupported(): Boolean

    abstract fun getUpdatePreparer(): UpdatePreparer
    override suspend fun applyUpdate(
        updateInfo: UpdateInfo,
    ) {
        if (!updateSupported()) {
            return
        }
        validateAppStateOnApplyUpdate()
        //it is only check for same instance
        // if I faced to multiple update (when user press "update" many times)
        // I have to cancel this suspension job and create a new instance instead
        if (preparing) {
            return
        }
        preparing = true

        var installationStarted = false
        try {
            val downloadSource = getBestDownloadSource(updateInfo)
            val updatePreparer = getUpdatePreparer()
            val preparedUpdate = updatePreparer.prepareUpdate(downloadSource)
            if (!preparedUpdate.isValid()) {
                return
            }
            val updateInstaller = getUpdateInstaller(preparedUpdate)
//            updateDownloader.removeUpdate(updateInfo)
            try {
                updateInstaller.installUpdate()
            } catch (e: Exception) {
                throw RuntimeException(
                    buildString {
                        appendLine("can't start installation")
                        e.localizedMessage?.let(this::append)
                    },
                    e,
                )
            }
            installationStarted = true
        } finally {
            preparing = installationStarted && installationStopsTheApp
        }
    }

    protected var preparing: Boolean = false

    /**
     * true when the installer is about to stop the app: the user must not start a second one in the meantime.
     * otherwise the app stays open, and the user can try again after a refusal
     */
    protected open val installationStopsTheApp: Boolean = true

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
