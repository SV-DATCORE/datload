package com.svdatcore.datload.desktop.deeplink

import com.svdatcore.datload.desktop.utils.AppInfo
import com.svdatcore.datload.desktop.utils.DesktopEntryCreator
import com.svdatcore.datload.desktop.utils.isAppInstalled

internal class LinuxDeepLinkRegistration : DeepLinkPlatformRegistration {
    override fun canBeRegistered(): Boolean {
        return AppInfo.isAppInstalled()
    }


    override fun register() {
        DesktopEntryCreator.createLinuxDesktopEntry(linuxSupportsDeepLink = true)
    }

    override fun unregister() {
        if (DesktopEntryCreator.linuxDesktopEntryExists()) {
            DesktopEntryCreator.createLinuxDesktopEntry(linuxSupportsDeepLink = false)
        }
    }
}
