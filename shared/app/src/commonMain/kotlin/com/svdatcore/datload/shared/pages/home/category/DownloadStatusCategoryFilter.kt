package com.svdatcore.datload.shared.pages.home.category

import com.svdatcore.core.downloader.monitor.IDownloadItemState
import com.svdatcore.core.util.compose.IconSource
import com.svdatcore.core.util.compose.StringSource

abstract class DownloadStatusCategoryFilter(
    val name: StringSource,
    val icon: IconSource,
) {
    abstract fun accept(iDownloadStatus: IDownloadItemState): Boolean
}
