package com.svdatcore.datload.desktop.cli.download.add.torrent

import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.options.validate
import com.svdatcore.core.util.torrent.TorrentLink
import com.svdatcore.datload.desktop.cli.download.add.shared.BaseNewDownload
import com.svdatcore.datload.integration.model.HttpDownloadCredentialsFromIntegration
import com.svdatcore.datload.integration.model.IDownloadCredentialsFromIntegration

/**
 * The app recognizes the torrent from its link, like the ones that come from the browser.
 */
class NewTorrentDownload : BaseNewDownload("torrent") {
    override fun help(context: Context) = "Download a torrent from a magnet link or the address of a .torrent file"

    val link by option("--link", help = "a magnet link, or the address of a .torrent file on a website")
        .required()
        .validate { link ->
            val parsed = TorrentLink.parse(link)
            require(parsed is TorrentLink.Magnet || parsed is TorrentLink.Web) {
                "this is not a magnet link or the address of a .torrent file"
            }
        }

    override fun createDownload(): IDownloadCredentialsFromIntegration {
        return HttpDownloadCredentialsFromIntegration(link = link, downloadPage = downloadPage)
    }
}
