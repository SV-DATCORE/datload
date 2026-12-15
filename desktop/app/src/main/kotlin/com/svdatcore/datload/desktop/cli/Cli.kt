package com.svdatcore.datload.desktop.cli

import com.svdatcore.datload.desktop.AppArguments
import com.svdatcore.datload.desktop.cli.download.Download
import com.svdatcore.datload.desktop.cli.gui.Gui
import com.svdatcore.datload.desktop.cli.nativemessaging.NativeMessagingCommand
import com.svdatcore.datload.desktop.utils.AppInfo
import com.svdatcore.datload.desktop.utils.AppProperties
import com.svdatcore.datload.desktop.utils.EntryType
import com.svdatcore.datload.desktop.utils.EntrypointInitializer
import com.svdatcore.datload.desktop.utils.isInDebugMode
import com.github.ajalt.clikt.command.SuspendingCliktCommand
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.versionOption
import com.svdatcore.core.util.logger.AppLogger

class Cli : SuspendingCliktCommand("DatloadCli") {

    val debug by option(AppArguments.Args.DEBUG).flag()

    init {
        versionOption(AppInfo.version.toString())
        subcommands(
            Gui(),
            Download(),
            NativeMessagingCommand(),
        )
    }

    override suspend fun run() {
        EntrypointInitializer.boot(
            debug = debug,
            entryType = EntryType.CLI,
        )
    }

}
