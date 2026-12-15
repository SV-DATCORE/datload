package com.svdatcore.datload.shared.storage.appsettings

actual object PlatformDefaultSettings : DefaultAppSettings() {
    override val useSparseFileAllocation: Boolean get() = true

    // the user chooses it in the settings, an app must not add itself to the startup of the computer silently
    override val autoStartOnBoot: Boolean get() = false

    val mergeTopBarWithTitleBar: Boolean get() = true
    val useNativeMenuBar: Boolean get() = false
    val useSystemTray: Boolean get() = true
}