package com.svdatcore.datload.android.pages.home.sections.cards

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.utils.ExceptionUtils
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.ui.MyColors

/** Sits on the tile of a [com.svdatcore.datload.shared.pages.home.DownloadKind], whose colour is the same in every theme. */
internal val cardThumbnailIcon = Color.White / 0.92f

internal val MyColors.cardSecondaryText: Color
    get() = onSurface / 0.75f

/** The plain error colour is too close to the background of the cards for small text. */
internal val MyColors.errorText: Color
    get() = lerp(error, onSurface, 0.35f)

internal fun MyColors.cardBarBrush(status: DownloadJobStatus): Brush = when (status) {
    DownloadJobStatus.Finished -> successGradient
    DownloadJobStatus.Downloading, DownloadJobStatus.Resuming -> primaryGradient
    DownloadJobStatus.IDLE -> warningGradient
    is DownloadJobStatus.PreparingFile -> infoGradient
    is DownloadJobStatus.Retrying -> errorGradient
    is DownloadJobStatus.Canceled ->
        if (ExceptionUtils.isNormalCancellation(status.e)) warningGradient else errorGradient
}
