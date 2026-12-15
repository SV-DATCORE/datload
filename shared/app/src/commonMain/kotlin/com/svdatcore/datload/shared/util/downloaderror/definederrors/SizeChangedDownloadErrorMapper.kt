package com.svdatcore.datload.shared.util.downloaderror.definederrors

import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import com.svdatcore.datload.shared.util.convertPositiveSizeToHumanReadable
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper.Companion.createErrorReason
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason
import com.svdatcore.core.downloader.exception.FileChangedException
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

object SizeChangedDownloadErrorMapper : DownloadErrorMapper, KoinComponent {
    private val sizeAndSpeedUnitProvider: SizeAndSpeedUnitProvider by inject()
    override fun accept(throwable: Throwable): Boolean {
        return throwable is FileChangedException.LengthChangedException
    }

    override fun getReason(throwable: Throwable): DownloadErrorReason {
        throwable as FileChangedException.LengthChangedException

        val oldSize =
            convertPositiveSizeToHumanReadable(
                throwable.lastContentLength,
                sizeAndSpeedUnitProvider.sizeUnit.value,
            )
        val newSize = convertPositiveSizeToHumanReadable(
            throwable.newContentLength,
            sizeAndSpeedUnitProvider.sizeUnit.value,
        )
        return createErrorReason(
            title = Res.string.download_error_reason_changed_size_title.asStringSource().getString(),
            description = Res.string.download_error_reason_changed_size_description.asStringSourceWithARgs(
                Res.string.download_error_reason_changed_size_description_createArgs(
                    oldSize = oldSize.getString(),
                    newSize = newSize.getString(),
                )
            ).getString(),
            suggestion = Res.string.download_error_reason_changed_size_suggestion.asStringSource().getString(),
            throwable = throwable,
        )
    }
}
