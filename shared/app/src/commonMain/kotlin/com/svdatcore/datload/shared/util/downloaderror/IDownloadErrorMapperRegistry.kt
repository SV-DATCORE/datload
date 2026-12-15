package com.svdatcore.datload.shared.util.downloaderror

interface IDownloadErrorMapperRegistry {
    fun getReason(throwable: Throwable): DownloadErrorReason?
}
