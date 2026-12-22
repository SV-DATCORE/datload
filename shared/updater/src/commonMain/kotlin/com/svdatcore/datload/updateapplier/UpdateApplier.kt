package com.svdatcore.datload.updateapplier

import com.svdatcore.datload.updatechecker.UpdateInfo
import io.github.z4kn4fein.semver.Version

interface UpdateApplier {
    fun updateSupported(): Boolean

    /** Downloads and checks an update, and leaves the app as it is. Null when it can't be installed here. */
    suspend fun prepareUpdate(updateInfo: UpdateInfo): ReadyUpdate?
    suspend fun applyUpdate(updateInfo: UpdateInfo)
    suspend fun cleanup()
}

/** An update that is on this computer, and only has to be installed. */
interface ReadyUpdate {
    val version: Version

    /** @param canStopApp see [UpdateInstaller.installUpdate] */
    suspend fun install(afterUpdate: AfterUpdate, canStopApp: () -> Boolean = { true }): InstallationResult
}

enum class InstallationResult {
    Started,

    /** the user needs the app, it can be installed later */
    Postponed,

    /** its file is gone, or another installation is already about to stop the app */
    Impossible,
}
