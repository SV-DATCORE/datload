package com.svdatcore.datload.desktop.cli.gui.deeplink

import com.svdatcore.datload.desktop.AppArguments
import com.svdatcore.datload.desktop.utils.singleInstance.SingleInstanceManager
import com.svdatcore.datload.shared.util.extractors.linkextractor.AppDeepLink
import com.github.ajalt.clikt.command.SuspendingCliktCommand
import com.github.ajalt.clikt.parameters.arguments.argument

class DeepLink : SuspendingCliktCommand(
    AppArguments.Commands.DEEPLINK
) {
    val deepLinkUri by argument(help = "Link to be handled by the application: ${AppDeepLink.scheme}://..., a magnet link or a .torrent file")
    override suspend fun run() {
        SingleInstanceManager.get().awokenAppSingleInstanceService().getService().useService {
            it.handleDeepLink(deepLinkUri)
        }
    }
}
