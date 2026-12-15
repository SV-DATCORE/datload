package com.svdatcore.datload.shared.pages.adddownload.multiple

import com.svdatcore.datload.shared.util.category.CategorySelectionMode
import com.svdatcore.core.downloader.NewDownloadItemProps
import kotlinx.coroutines.Deferred

fun interface OnRequestDownloadMultipleItem {
    operator fun invoke(
        items: List<NewDownloadItemProps>,
        categorySelectionMode: CategorySelectionMode?,
    ): Deferred<List<Long>>
}
