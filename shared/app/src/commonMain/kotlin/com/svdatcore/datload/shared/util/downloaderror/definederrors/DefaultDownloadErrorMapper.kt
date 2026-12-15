package com.svdatcore.datload.shared.util.downloaderror.definederrors

import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper.Companion.createErrorReason
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason
import com.svdatcore.core.downloader.exception.FileChangedException
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs

object DefaultDownloadErrorMapper : DownloadErrorMapper {

    override fun accept(throwable: Throwable): Boolean {
        return true
    }

    override fun getReason(throwable: Throwable): DownloadErrorReason {
        val exceptionName = throwable::class.simpleName
            ?: Res.string.unknown.asStringSource().getString()
        val message = throwable.localizedMessage
            ?: Res.string.unknown.asStringSource().getString()
        return createErrorReason(
            title = Res.string.download_error_reason_default_title.asStringSource().getString(),
            description = Res.string.download_error_reason_default_description.asStringSourceWithARgs(
                Res.string.download_error_reason_default_description_createArgs(
                    exceptionName = exceptionName,
                    exceptionMessage = message,
                )
            ).getString(),
            suggestion = Res.string.download_error_reason_default_suggestion.asStringSource().getString(),
            throwable = throwable,
        )
    }
}
