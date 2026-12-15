package com.svdatcore.datload.shared.util.downloaderror.definederrors

import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import com.svdatcore.datload.shared.util.convertPositiveSizeToHumanReadable
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper.Companion.createErrorReason
import com.svdatcore.core.downloader.exception.NoSpaceInStorageException
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class NotEnoughStorageAvailableExceptionMapper : DownloadErrorMapper, KoinComponent {
    private val sizeUnitProvider: SizeAndSpeedUnitProvider by inject()
    override fun accept(throwable: Throwable): Boolean {
        return throwable is NoSpaceInStorageException
    }

    override fun getReason(throwable: Throwable): DownloadErrorReason {
        throwable as NoSpaceInStorageException
        val required = convertPositiveSizeToHumanReadable(
            throwable.required,
            sizeUnitProvider.sizeUnit.value,
        ).getString()
        val available = convertPositiveSizeToHumanReadable(
            throwable.available,
            sizeUnitProvider.sizeUnit.value,
        ).getString()

        return createErrorReason(
            title = Res.string.download_error_reason_no_space_title.asStringSource().getString(),
            description = Res.string.download_error_reason_no_space_description.asStringSourceWithARgs(
                Res.string.download_error_reason_no_space_description_createArgs(
                    required = required,
                    available = available,
                )
            ).getString(),
            suggestion = Res.string.download_error_reason_no_space_suggestion.asStringSource().getString(),
            throwable = throwable,
        )
    }
}
