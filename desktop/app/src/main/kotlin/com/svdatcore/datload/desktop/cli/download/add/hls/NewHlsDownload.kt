package com.svdatcore.datload.desktop.cli.download.add.hls

import com.svdatcore.datload.desktop.cli.download.add.shared.BaseNewDownload
import com.svdatcore.datload.integration.model.HLSDownloadCredentialsFromIntegration
import com.svdatcore.datload.integration.model.IDownloadCredentialsFromIntegration

class NewHlsDownload : BaseNewDownload("hls") {

    val link by linkOption()
    val headers by headersOption()


    override fun createDownload(): IDownloadCredentialsFromIntegration {
        return HLSDownloadCredentialsFromIntegration(
            link = link,
            headers = headers.toMap(),
            downloadPage = downloadPage,
        )
    }
}
