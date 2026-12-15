package com.svdatcore.datload.android.pages.home

import arrow.optics.optics
import com.svdatcore.datload.android.pages.home.sections.sort.DownloadSortBy
import com.svdatcore.datload.shared.ui.widget.sort.Sort
import kotlinx.serialization.Serializable

@optics
@Serializable
data class HomePageStateToPersist(
    val sortBy: Sort<DownloadSortBy> = Sort<DownloadSortBy>(DownloadSortBy.DataAdded, Sort.DEFAULT_IS_DESCENDING)
) {
    companion object {}
}
