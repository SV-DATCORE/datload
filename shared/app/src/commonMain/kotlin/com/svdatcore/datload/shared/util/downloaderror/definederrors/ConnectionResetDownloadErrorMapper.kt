package com.svdatcore.datload.shared.util.downloaderror.definederrors

import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper.Companion.createErrorReason
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs
import java.net.SocketException

object ConnectionResetDownloadErrorMapper : DownloadErrorMapper {
    override fun accept(throwable: Throwable): Boolean {
        return (throwable is SocketException && throwable.message?.contains("Connection reset") == true)
    }

    override fun getReason(throwable: Throwable): DownloadErrorReason {
        return createErrorReason(
            title = Res.string.download_error_reason_connection_reset_title.asStringSource().getString(),
            description = Res.string.download_error_reason_connection_reset_description.asStringSource().getString(),
            suggestion = Res.string.download_error_reason_connection_reset_suggestion.asStringSource().getString(),
            throwable = throwable,
        )
    }
}
