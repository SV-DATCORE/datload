package com.svdatcore.datload.shared.util.downloaderror.definederrors

import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper.Companion.createErrorReason
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason
import com.svdatcore.core.downloader.exception.PrepareDestinationFailedException
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs

object DestinationExceptionDownloadErrorMapper : DownloadErrorMapper {
    override fun accept(throwable: Throwable): Boolean {
        return (throwable is PrepareDestinationFailedException)
    }

    override fun getReason(throwable: Throwable): DownloadErrorReason {
        val causeClassName: String
        val causeMessage: String
        val cause = throwable.cause
        if (cause != null) {
            causeClassName = cause::class.simpleName ?: Res.string.unknown.asStringSource().getString()
            causeMessage = cause.localizedMessage ?: Res.string.unknown.asStringSource().getString()
        } else {
            val unknown = Res.string.unknown.asStringSource().getString()
            causeClassName = unknown
            causeMessage = unknown
        }
        return createErrorReason(
            title = Res.string.download_error_reason_destination_title.asStringSource().getString(),
            description = Res.string.download_error_reason_destination_description.asStringSourceWithARgs(
                Res.string.download_error_reason_destination_description_createArgs(
                    exceptionName = causeClassName,
                    exceptionMessage = causeMessage,
                )
            ).getString(),
            suggestion = Res.string.download_error_reason_destination_suggestion.asStringSource().getString(),
            throwable = throwable,
        )
    }
}
