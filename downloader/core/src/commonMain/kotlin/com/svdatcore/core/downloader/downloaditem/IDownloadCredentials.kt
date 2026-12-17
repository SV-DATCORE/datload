package com.svdatcore.core.downloader.downloaditem

import arrow.core.None
import arrow.core.Option


interface IDownloadCredentials {
    val link: String
    val downloadPage: String?

    fun validateCredentials()

    fun copy(
        link: Option<String> = None,
        downloadPage: Option<String?> = None,
    ): IDownloadCredentials
}
