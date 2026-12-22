package com.svdatcore.datload.shared.pages.adddownload

import kotlinx.serialization.Serializable

@Serializable
data class SilentImportOptions(
    val silentDownload: Boolean,
)

/** @property isAlreadyChosen the user has just chosen these files, they are selected when the window opens */
@Serializable
data class ImportOptions(
    val silentImport: SilentImportOptions? = null,
    val isAlreadyChosen: Boolean = false,
)
