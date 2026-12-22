package com.svdatcore.datload.shared.util.siteexplorer

/** @property depth how many links are followed from the first page, zero for this page alone */
data class SiteExplorationRequest(
    val address: SiteAddress,
    val depth: Int,
)

/**
 * @property page where it was found
 * @property size null when the site did not say it
 */
data class SiteFile(
    val link: String,
    val name: String,
    val page: String,
    val size: Long? = null,
)

/** What is known at a given moment of the exploration. */
data class SiteExploration(
    val files: List<SiteFile> = emptyList(),
    val knownPages: Int = 0,
    val visitedPages: Int = 0,
    val failedPages: Int = 0,
    /** why the first page could not be read, nothing can be found without it */
    val startFailure: Throwable? = null,
    val isLimitReached: Boolean = false,
    val isFinished: Boolean = false,
)
