package com.svdatcore.datload.android.pages.home.sections.rail

import com.svdatcore.datload.android.pages.home.HomeComponent.FilterMode
import com.svdatcore.datload.shared.pages.home.category.DefinedStatusCategories
import com.svdatcore.datload.shared.pages.home.category.DownloadStatusCategoryFilter

/** An entry of the rail that can be the current one. */
sealed interface RailEntry {
    data class Status(val filter: DownloadStatusCategoryFilter) : RailEntry
    data class FileCategory(val categoryId: Long) : RailEntry
    data object Queues : RailEntry
}

/** The rail entry that stands for what the list currently shows. */
internal fun railEntryOf(filterMode: FilterMode): RailEntry = when (filterMode) {
    is FilterMode.Queue -> RailEntry.Queues
    is FilterMode.Status -> filterMode.category
        ?.let { RailEntry.FileCategory(it.id) }
        ?: RailEntry.Status(filterMode.downloadStatus)
}

/** False as soon as a filter or a search may be hiding downloads. */
internal fun FilterMode.showsEveryDownload(search: String): Boolean =
    search.isBlank() && this == FilterMode.Status(DefinedStatusCategories.All, category = null)
