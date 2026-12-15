package com.svdatcore.datload.desktop.youtube.link

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * A link to one YouTube video.
 * Only the checked video id is kept: nothing else typed by the user reaches the command line.
 */
@ConsistentCopyVisibility
data class YouTubeLink private constructor(val videoId: String) {
    val canonicalUrl: String get() = "https://www.youtube.com/watch?v=$videoId"

    companion object {
        private val videoIdPattern = Regex("[A-Za-z0-9_-]{11}")
        private val siteHosts = setOf("youtube.com", "youtube-nocookie.com")
        private const val SHORT_HOST = "youtu.be"
        private val pathsWithId = setOf("shorts", "live", "embed", "v")

        fun isVideoId(value: String): Boolean = videoIdPattern.matches(value)

        fun parse(link: String): YouTubeLink? {
            val url = link.trim().toHttpUrlOrNull() ?: return null
            return findVideoId(url)
                ?.takeIf(::isVideoId)
                ?.let(::YouTubeLink)
        }

        private fun findVideoId(url: HttpUrl): String? {
            val segments = url.pathSegments
            return when {
                url.host == SHORT_HOST || url.host == "www.$SHORT_HOST" -> segments.first()
                !isSiteHost(url.host) -> null
                segments.first() == "watch" -> url.queryParameter("v")
                segments.first() in pathsWithId -> segments.getOrNull(1)
                else -> null
            }
        }

        private fun isSiteHost(host: String): Boolean {
            return siteHosts.any { host == it || host.endsWith(".$it") }
        }
    }
}
