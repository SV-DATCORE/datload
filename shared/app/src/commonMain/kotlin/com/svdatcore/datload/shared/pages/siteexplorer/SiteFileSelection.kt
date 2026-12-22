package com.svdatcore.datload.shared.pages.siteexplorer

import com.svdatcore.datload.shared.util.category.Category
import com.svdatcore.datload.shared.util.siteexplorer.SiteFile

/** @property category null for the files that no category accepts */
data class SiteFileKind(val category: Category?, val count: Int)

/**
 * The files found on a site, as the user filters and chooses them.
 *
 * @property chosen the links of the checked files, only the visible ones are downloaded
 */
data class SiteFileSelection(
    val files: List<SiteFile> = emptyList(),
    val categories: List<Category> = emptyList(),
    val filter: Filter = Filter.Everything,
    val searched: String = "",
    val chosen: Set<String> = emptySet(),
) {
    sealed interface Filter {
        data object Everything : Filter
        data class OfCategory(val id: Long?) : Filter
    }

    private val categoryOfFiles: Map<String, Category?> by lazy {
        files.associate { file -> file.link to categories.firstOrNull { it.hasFileTypes && it.acceptFileName(file.name) } }
    }

    val kinds: List<SiteFileKind> by lazy {
        categoryOfFiles.values.groupingBy { it }.eachCount()
            .map { (category, count) -> SiteFileKind(category, count) }
            .sortedByDescending { it.count }
    }

    val visible: List<SiteFile> by lazy {
        val words = searched.trim().split(' ').filter { it.isNotEmpty() }
        files.filter { file ->
            val isWantedKind = when (filter) {
                Filter.Everything -> true
                is Filter.OfCategory -> categoryOfFiles[file.link]?.id == filter.id
            }
            isWantedKind && words.all { file.name.contains(it, ignoreCase = true) || file.link.contains(it, ignoreCase = true) }
        }
    }

    val toDownload: List<SiteFile> by lazy { visible.filter { it.link in chosen } }
    val isEverythingChosen: Boolean get() = visible.isNotEmpty() && toDownload.size == visible.size

    fun choose(link: String, isChosen: Boolean) = copy(chosen = if (isChosen) chosen + link else chosen - link)

    fun chooseVisible(isChosen: Boolean): SiteFileSelection {
        val links = visible.map { it.link }.toSet()
        return copy(chosen = if (isChosen) chosen + links else chosen - links)
    }
}
