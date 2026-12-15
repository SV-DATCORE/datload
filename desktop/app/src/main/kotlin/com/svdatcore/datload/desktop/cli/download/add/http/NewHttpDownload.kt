package com.svdatcore.datload.desktop.cli.download.add.http

import com.svdatcore.datload.desktop.cli.download.add.shared.BaseNewDownload
import com.svdatcore.datload.integration.model.HttpDownloadCredentialsFromIntegration
import com.svdatcore.datload.integration.model.IDownloadCredentialsFromIntegration

class NewHttpDownload : BaseNewDownload("http") {
    val link by linkOption()
    val headers by headersOption()

    override fun createDownload(): IDownloadCredentialsFromIntegration {
        return HttpDownloadCredentialsFromIntegration(
            link = link,
            headers = headers.toMap(),
            downloadPage = downloadPage,
        )
    }
}
