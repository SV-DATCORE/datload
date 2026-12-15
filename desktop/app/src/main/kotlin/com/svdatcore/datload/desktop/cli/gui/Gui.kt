package com.svdatcore.datload.desktop.cli.gui

import com.svdatcore.datload.desktop.cli.gui.deeplink.DeepLink
import com.svdatcore.datload.desktop.cli.gui.exit.Exit
import com.svdatcore.datload.desktop.cli.gui.integration.Integration
import com.svdatcore.datload.desktop.cli.gui.run.RunGui
import com.svdatcore.datload.desktop.cli.gui.startifnotstarted.StartIfNotStarted
import com.github.ajalt.clikt.command.SuspendingCliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.subcommands

class Gui : SuspendingCliktCommand("gui") {
    init {
        subcommands(RunGui())
        subcommands(Integration())
        subcommands(StartIfNotStarted())
        subcommands(DeepLink())
        subcommands(Exit())
    }

    override fun help(context: Context) = "GUI options"
    override suspend fun run() = Unit
}
