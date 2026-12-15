package com.svdatcore.datload.shared.util.extractors.linkextractor

import com.svdatcore.datload.shared.util.extractors.Extractor
import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials


interface DownloadCredentialExtractor<T> : Extractor<T, List<IDownloadCredentials>> {
    override fun extract(input: T): List<IDownloadCredentials>
}

