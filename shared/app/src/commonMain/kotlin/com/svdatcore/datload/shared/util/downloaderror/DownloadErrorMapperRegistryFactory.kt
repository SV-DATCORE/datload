package com.svdatcore.datload.shared.util.downloaderror

import com.svdatcore.datload.shared.util.downloaderror.definederrors.*

class DownloadErrorMapperRegistryFactory {
    private fun getAvailableMappers(): List<DownloadErrorMapper> {
        return listOf(
            HttpStatusDownloadErrorMapper,
            UnknownHostErrorMapper,
            ChangedToWebPageDownloadErrorMapper,
            ConnectionResetDownloadErrorMapper,
            DestinationExceptionDownloadErrorMapper,
            EtagChangedDownloadErrorMapper,
            SizeChangedDownloadErrorMapper,
            ResumeSupportChangedDownloadErrorMapper,
            TimeoutErrorMapper,
            SSLNotTrustedErrorMapper,
            ProxyScriptDownloadErrorMapper,
            NotEnoughStorageAvailableExceptionMapper(),
            // at last
            DefaultDownloadErrorMapper,
        )
    }


    /**
     * @param platformMappers for the downloaders that only exist on one platform, they are asked first
     */
    fun createRegistry(platformMappers: List<DownloadErrorMapper> = emptyList()): IDownloadErrorMapperRegistry {
        return DownloadErrorMapperRegistry(
            platformMappers + getAvailableMappers()
        )
    }
}
