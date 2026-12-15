package com.svdatcore.datload.shared.downloaderinui.http

import com.svdatcore.datload.shared.downloaderinui.CredentialAndItemMapper
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadItem
import com.svdatcore.core.downloader.downloaditem.http.withHttpCredentials

object HttpCredentialsToItemMapper : CredentialAndItemMapper<HttpDownloadCredentials, HttpDownloadItem> {
    override fun itemToCredentials(item: HttpDownloadItem): HttpDownloadCredentials {
        return HttpDownloadCredentials.from(item)
    }

    override fun appliedCredentialsToItem(
        item: HttpDownloadItem,
        credentials: HttpDownloadCredentials
    ): HttpDownloadItem {
        return item.copy().withHttpCredentials(credentials)
    }

    override fun itemWithEditedName(item: HttpDownloadItem, name: String): HttpDownloadItem {
        return item.copy(name = name)
    }

    override fun credentialsWithEditedLink(
        credentials: HttpDownloadCredentials,
        link: String
    ): HttpDownloadCredentials {
        return credentials.copy(link = link)
    }

}
