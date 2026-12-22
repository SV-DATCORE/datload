package com.svdatcore.datload.shared.util.siteexplorer

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** The part of the web which is explored: a site with its subdomains, or only one of its folders. */
class SiteAddress private constructor(val start: HttpUrl, private val isFolderOnly: Boolean) {
    private val host = start.host.removePrefix(WWW)
    private val folder = start.encodedPath.substringBeforeLast('/') + '/'

    /** Without its fragment: it is the same page for the server. */
    fun pageOf(link: String): HttpUrl? {
        val url = link.toHttpUrlOrNull()?.withoutFragment() ?: return null
        val isSameSite = url.host == host || url.host.endsWith(".$host")
        val isSameFolder = !isFolderOnly || (url.host == start.host && url.encodedPath.startsWith(folder))
        return url.takeIf { isSameSite && isSameFolder }
    }

    /** Where the first page really is, when its address only leads to it. */
    fun redirectedTo(link: String): SiteAddress {
        return link.toHttpUrlOrNull()?.let { SiteAddress(it.withoutFragment(), isFolderOnly) } ?: this
    }

    companion object {
        private const val WWW = "www."

        fun parse(address: String, isFolderOnly: Boolean = false): SiteAddress? {
            val trimmed = address.trim()
            val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
            val url = withScheme.toHttpUrlOrNull() ?: return null
            return SiteAddress(url.withoutFragment(), isFolderOnly)
        }

        private fun HttpUrl.withoutFragment() = newBuilder().fragment(null).build()
    }
}
