package com.svdatcore.datload.desktop.cli.download.add

import com.svdatcore.datload.desktop.cli.download.add.hls.NewHlsDownload
import com.svdatcore.datload.desktop.cli.download.add.http.NewHttpDownload
import com.svdatcore.datload.desktop.cli.download.add.torrent.NewTorrentDownload
import com.github.ajalt.clikt.command.SuspendingCliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.subcommands

class AddDownload : SuspendingCliktCommand("add") {
    override fun help(context: Context) = "Add new download"

    init {
        subcommands(
            NewHttpDownload(),
            NewHlsDownload(),
            NewTorrentDownload(),
        )
    }

    override suspend fun run() = Unit
}
