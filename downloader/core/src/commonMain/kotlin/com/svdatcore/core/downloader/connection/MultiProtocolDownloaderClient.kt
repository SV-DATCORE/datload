package com.svdatcore.core.downloader.connection

import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import com.svdatcore.core.downloader.downloaditem.http.IHttpBasedDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.http.IHttpDownloadCredentials
import com.svdatcore.core.util.FtpLink

/** Asks the client which speaks the protocol of the link. */
class MultiProtocolDownloaderClient(
    private val http: HttpDownloaderClient,
    private val ftp: HttpDownloaderClient,
) : HttpDownloaderClient() {
    private fun clientOf(credentials: IHttpBasedDownloadCredentials): HttpDownloaderClient =
        if (FtpLink.isFtp(credentials.link)) ftp else http

    override suspend fun actualHead(
        credentials: IHttpDownloadCredentials,
        start: Long?,
        end: Long?,
    ): HttpResponseInfo = clientOf(credentials).head(credentials, start, end)

    override suspend fun actualConnect(
        credentials: IHttpBasedDownloadCredentials,
        start: Long?,
        end: Long?,
    ): Connection<HttpResponseInfo> = clientOf(credentials).connect(credentials, start, end)
}
