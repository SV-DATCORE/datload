package com.svdatcore.datload.shared.util.downloaderror

import com.svdatcore.core.downloader.exception.TooManyErrorException
import com.svdatcore.core.downloader.utils.ExceptionUtils
import com.svdatcore.core.util.ifThen


class DownloadErrorMapperRegistry(
    val exceptionMappers: List<DownloadErrorMapper>
) : IDownloadErrorMapperRegistry {

    override fun getReason(throwable: Throwable): DownloadErrorReason? {
        if (ExceptionUtils.isNormalCancellation(throwable)) {
            return null
        }
        val actualThrowable = throwable.ifThen(throwable is TooManyErrorException) {
            throwable.findActualDownloadErrorCause()
        }
        return exceptionMappers
            .asSequence()
            .filter {
                it.accept(actualThrowable)
            }.firstNotNullOfOrNull {
                runCatching {
                    it.getReason(actualThrowable)
                }.getOrNull()
            }
    }
}
