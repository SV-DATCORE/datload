package com.svdatcore.datload.desktop.cli.gui.exit

import com.svdatcore.datload.desktop.AppArguments
import com.svdatcore.datload.desktop.utils.singleInstance.SingleInstanceManager
import com.github.ajalt.clikt.command.SuspendingCliktCommand

class Exit : SuspendingCliktCommand(AppArguments.Commands.EXIT) {
    override suspend fun run() {
        val singleInstance = SingleInstanceManager.get()
        runCatching {
            singleInstance.singleInstanceService().useService {
                it.exit()
            }
        }
    }
}
