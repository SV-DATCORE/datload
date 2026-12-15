package com.svdatcore.datload.desktop.cli.nativemessaging.uninstall

import com.svdatcore.datload.desktop.AppArguments
import com.svdatcore.datload.desktop.nativemessaging.NativeMessaging
import com.svdatcore.datload.desktop.nativemessaging.host.NativeMessagingHostLauncher
import com.github.ajalt.clikt.command.SuspendingCliktCommand
import com.github.ajalt.clikt.core.Context
import kotlinx.serialization.json.Json

class NativeMessagingUninstallCommand : SuspendingCliktCommand(
    "uninstall"
) {

    override fun help(context: Context): String = "Uninstalls the native messaging host manifest file"

    override suspend fun run() {
        NativeMessaging.getDefault(Json).uninstallManifests()
    }
}
