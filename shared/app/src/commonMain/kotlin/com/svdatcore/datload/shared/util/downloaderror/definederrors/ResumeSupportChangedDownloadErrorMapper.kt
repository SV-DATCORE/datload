package com.svdatcore.datload.shared.util.downloaderror.definederrors

import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper.Companion.createErrorReason
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason
import com.svdatcore.core.downloader.exception.ServerPartIsNotTheSameAsWeExpectException
import com.svdatcore.core.downloader.exception.ServerResumeSupportChangeException
import com.svdatcore.core.util.compose.asStringSource

object ResumeSupportChangedDownloadErrorMapper : DownloadErrorMapper {
    override fun accept(throwable: Throwable): Boolean {
        return throwable is ServerResumeSupportChangeException
    }

    override fun getReason(throwable: Throwable): DownloadErrorReason {
        return createErrorReason(
            title = Res.string.download_error_reason_server_resume_change_title.asStringSource().getString(),
            description = Res.string.download_error_reason_server_resume_change_description.asStringSource()
                .getString(),
            suggestion = Res.string.download_error_reason_server_resume_change_suggestion.asStringSource().getString(),
            throwable = throwable,
        )
    }
}
