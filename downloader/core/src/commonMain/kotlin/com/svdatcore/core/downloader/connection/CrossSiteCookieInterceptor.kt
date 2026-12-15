package com.svdatcore.core.downloader.connection

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Removes the cookies when a server redirects to another website, as browsers do.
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
        return chain.proceed(request.newBuilder().removeHeader("Cookie").build())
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
