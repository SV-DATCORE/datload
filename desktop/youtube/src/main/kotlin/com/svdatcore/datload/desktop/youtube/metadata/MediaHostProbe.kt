package com.svdatcore.datload.desktop.youtube.metadata

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

/**
 * Tells if a media server answers. The result is kept for a while: a list of videos often shares the same servers.
 */
class MediaHostProbe(
    private val canConnect: (host: String) -> Boolean = ::canOpenConnection,
    private val now: () -> Long = System::currentTimeMillis,
) : (String) -> Boolean {
    private data class Answer(val isReachable: Boolean, val at: Long)

    private val answers = ConcurrentHashMap<String, Answer>()

    override fun invoke(host: String): Boolean {
        val known = answers[host]?.takeIf { now() - it.at < LIFETIME_MILLIS }
        if (known != null) return known.isReachable
        return canConnect(host).also { answers[host] = Answer(it, now()) }
    }

    companion object {
        const val LIFETIME_MILLIS = 5L * 60 * 1000
    }
}

private const val HTTPS_PORT = 443
private const val CONNECT_TIMEOUT_MILLIS = 3_000

private fun canOpenConnection(host: String): Boolean {
    return try {
        Socket().use { it.connect(InetSocketAddress(host, HTTPS_PORT), CONNECT_TIMEOUT_MILLIS) }
        true
    } catch (_: IOException) {
        false
    }
}
