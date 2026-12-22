package com.svdatcore.core.downloader.connection

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Removes the cookies when a server redirects to another website, and only tells it the name of the site that the user
 * comes from, as browsers do.
 * OkHttp only does it for the "Authorization" header.
 *
 * It has to be a network interceptor: the others do not see the redirections.
 */
internal object CrossSiteCookieInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (canReceiveCookiesOf(request.url, chain.call().request().url)) {
            return chain.proceed(request)
        }
        val referer = request.header("Referer")?.let { refererAfterRedirect(it, request.url, chain.call().request().url) }
        return chain.proceed(
            request.newBuilder()
                .removeHeader("Cookie")
                .apply { if (referer == null) removeHeader("Referer") else header("Referer", referer) }
                .build()
        )
    }
}

/**
 * The address of a page can contain a secret, it was given because the file was on the same site.
 *
 * @return null when nothing must be said
 */
internal fun refererAfterRedirect(referer: String, target: HttpUrl, origin: HttpUrl): String? {
    val page = referer.toHttpUrlOrNull() ?: return referer
    val isPageOfOrigin = page.scheme == origin.scheme && page.host == origin.host && page.port == origin.port
    return when {
        !isPageOfOrigin -> referer
        page.isHttps && !target.isHttps -> null
        else -> page.newBuilder().username("").password("").encodedPath("/").query(null).fragment(null).build().toString()
    }
}

/** Both addresses must belong to the same website, and an encrypted cookie must stay encrypted. */
internal fun canReceiveCookiesOf(target: HttpUrl, origin: HttpUrl): Boolean {
    val staysEncrypted = target.isHttps || !origin.isHttps
    return staysEncrypted && (target.host == origin.host || isSameWebsite(target, origin))
}

private fun isSameWebsite(target: HttpUrl, origin: HttpUrl): Boolean {
    // null for IP addresses and public suffixes, like github.io
    val website = origin.topPrivateDomain() ?: return false
    return website == target.topPrivateDomain()
}
