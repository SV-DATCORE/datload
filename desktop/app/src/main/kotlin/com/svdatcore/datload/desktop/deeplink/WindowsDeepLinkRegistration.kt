package com.svdatcore.datload.desktop.deeplink

import com.svdatcore.datload.desktop.utils.AppInfo
import com.svdatcore.datload.desktop.utils.isAppInstalled
import com.svdatcore.datload.shared.util.extractors.linkextractor.AppDeepLink
import com.svdatcore.core.util.desktop.WindowsRegistry
import java.io.File

internal class WindowsDeepLinkRegistration : DeepLinkPlatformRegistration {
    override fun canBeRegistered(): Boolean {
        return AppInfo.isAppInstalled()
    }

    override fun register() {
        val command = requireNotNull(findCommand()) { "Could not locate the app executable" }
        val schemeKey = "HKCU\\Software\\Classes\\${AppDeepLink.scheme}"
        WindowsRegistry.setValueInRegistry(schemeKey, null, "URL:${AppInfo.displayName}")
        WindowsRegistry.setValueInRegistry(schemeKey, "URL Protocol", "")
        WindowsRegistry.setValueInRegistry(
            "$schemeKey\\shell\\open\\command",
            null,
            command,
        )
        WindowsTorrentAssociation(command).register()
    }

    override fun unregister() {
        WindowsRegistry.removePathInRegistry(
            "HKCU\\Software\\Classes\\${AppDeepLink.scheme}"
        )
        findCommand()?.let { WindowsTorrentAssociation(it).unregister() }
    }

    private fun findCommand(): String? {
        val launcher = AppInfo.mainExeFile?.let(::File)?.takeIf { it.isFile } ?: return null
        return "\"${launcher.path}\" \"%1\""
    }
}
