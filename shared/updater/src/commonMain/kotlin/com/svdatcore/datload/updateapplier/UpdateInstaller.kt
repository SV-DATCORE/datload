package com.svdatcore.datload.updateapplier

/** What the app does once its new version is in place. */
enum class AfterUpdate { OpenWindow, StayInBackground, StayClosed }

interface UpdateInstaller {
    /**
     * @param canStopApp asked until the app is stopped, because the user can come back while the files are extracted
     * @return false when it was given up for this reason, the app is then as it was
     */
    fun installUpdate(afterUpdate: AfterUpdate, canStopApp: () -> Boolean): Boolean
}
