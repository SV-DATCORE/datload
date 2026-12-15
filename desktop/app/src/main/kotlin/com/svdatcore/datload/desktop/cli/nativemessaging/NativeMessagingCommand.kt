package com.svdatcore.datload.desktop.cli.nativemessaging

import com.svdatcore.datload.desktop.AppArguments
import com.svdatcore.datload.desktop.cli.nativemessaging.install.NativeMessagingInstallCommand
import com.svdatcore.datload.desktop.cli.nativemessaging.run.NativeMessagingRunRunCommand
import com.svdatcore.datload.desktop.cli.nativemessaging.uninstall.NativeMessagingUninstallCommand
import com.github.ajalt.clikt.command.SuspendingCliktCommand
import com.github.ajalt.clikt.core.subcommands

class NativeMessagingCommand : SuspendingCliktCommand(
    "native-messaging"
) {

    init {
        subcommands(
            NativeMessagingInstallCommand(),
            NativeMessagingUninstallCommand(),
            NativeMessagingRunRunCommand(),
        )
    }

    override suspend fun run() = Unit
}

