package com.svdatcore.datload.shared.storage.appsettings

actual object PlatformDefaultSettings : DefaultAppSettings() {
    override val useSparseFileAllocation: Boolean get() = true

    val browserIconInLauncher: Boolean get() = false
}