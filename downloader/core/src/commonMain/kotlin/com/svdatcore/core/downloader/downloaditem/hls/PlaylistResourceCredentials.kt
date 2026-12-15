package com.svdatcore.core.downloader.downloaditem.hls

import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import com.svdatcore.core.util.HttpUrlUtils
import okhttp3.HttpUrl

/**
 * headers that say nothing about who the user is, so any server may receive them.
 * everything else (cookies, tokens, unknown headers...) stays on the server of the playlist
 */
private val impersonalHeaders = setOf("accept", "accept-language", "origin", "referer", "user-agent")
private val impersonalHeaderPrefixes = listOf("sec-fetch-", "sec-ch-ua")

/**
 * Credentials for a [resource] that the playlist points to, a segment for example.
 *
 * Many servers only give the segments to a request that looks like the one of the playlist (same referer, cookies...).
 * A playlist can point to any server, so what identifies the user is only sent to the origin of the playlist itself.
 */
internal fun IHLSCredentials.forPlaylistResource(resource: HttpUrl): HttpDownloadCredentials {
    val isSameOrigin = HttpUrlUtils.createURL(link).hasSameOrigin(resource)
    return HttpDownloadCredentials(
        link = resource.toString(),
        headers = if (isSameOrigin) headers else headers?.filterKeys(::isImpersonalHeader),
        username = username.takeIf { isSameOrigin },
        password = password.takeIf { isSameOrigin },
        downloadPage = downloadPage,
        userAgent = userAgent,
    )
}

private fun HttpUrl.hasSameOrigin(other: HttpUrl): Boolean {
    return scheme == other.scheme && host == other.host && port == other.port
}

private fun isImpersonalHeader(name: String): Boolean {
    val lowercaseName = name.lowercase()
    return lowercaseName in impersonalHeaders ||
            impersonalHeaderPrefixes.any { lowercaseName.startsWith(it) }
}
