package com.svdatcore.datload.shared.util.siteexplorer

import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.hls.HLSDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Many sites only give their files to a visitor who comes from their pages. */
fun IDownloadCredentials.comingFrom(page: String): IDownloadCredentials {
    val referer = refererFor(link, page)
    val headers = referer?.let { mapOf("Referer" to it) }
    return when (this) {
        is HttpDownloadCredentials -> copy(headers = this.headers ?: headers, downloadPage = page)
        is HLSDownloadCredentials -> copy(headers = this.headers ?: headers, downloadPage = page)
        else -> this
    }
}

/** Like a browser: another site only learns the name of the site, not the page. */
internal fun refererFor(link: String, page: String): String? {
    val from = page.toHttpUrlOrNull() ?: return null
    val to = link.toHttpUrlOrNull() ?: return null
    if (from.isHttps && !to.isHttps) return null
    val isSameOrigin = from.scheme == to.scheme && from.host == to.host && from.port == to.port
    return if (isSameOrigin) from.withoutAccount().toString() else from.origin()
}

private fun HttpUrl.withoutAccount() = newBuilder().username("").password("").fragment(null).build()
private fun HttpUrl.origin() = withoutAccount().resolve("/").toString()
