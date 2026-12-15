package com.svdatcore.datload.android.pages.home

import com.svdatcore.datload.shared.pages.adddownload.AddDownloadCredentialsInUiProps
import com.svdatcore.datload.shared.util.extractors.linkextractor.DefaultDownloadCredentialsExtractor
import com.svdatcore.datload.shared.util.extractors.linkextractor.DownloadCredentialExtractor

/** The downloads found in a text that was pasted, typed or scanned. Empty when it holds no link. */
internal fun findPastedLinks(
    text: String,
    extractor: DownloadCredentialExtractor<String> = DefaultDownloadCredentialsExtractor,
): List<AddDownloadCredentialsInUiProps> {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return emptyList()
    return extractor.extract(trimmed).map { AddDownloadCredentialsInUiProps(it) }
}
