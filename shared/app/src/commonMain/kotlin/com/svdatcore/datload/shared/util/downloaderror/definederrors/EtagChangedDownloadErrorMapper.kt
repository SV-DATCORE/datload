package com.svdatcore.datload.shared.util.downloaderror.definederrors

import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper.Companion.createErrorReason
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason
import com.svdatcore.core.downloader.exception.FileChangedException
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs

object EtagChangedDownloadErrorMapper : DownloadErrorMapper {
    override fun accept(throwable: Throwable): Boolean {
        return throwable is FileChangedException.ETagChangedException
    }

    override fun getReason(throwable: Throwable): DownloadErrorReason {
        throwable as FileChangedException.ETagChangedException
        val oldEtag = throwable.oldETag
        val newEtag = throwable.newETag
        return createErrorReason(
            title = Res.string.download_error_reason_changed_etag_title.asStringSource().getString(),
            description = Res.string.download_error_reason_changed_etag_description.asStringSourceWithARgs(
                Res.string.download_error_reason_changed_etag_description_createArgs(
                    oldETag = oldEtag,
                    newETag = newEtag,
                )
            ).getString(),
            suggestion = Res.string.download_error_reason_changed_etag_suggestion.asStringSource().getString(),
            throwable = throwable,
        )
    }
}
