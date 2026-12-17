package com.svdatcore.core.util.torrent

import java.net.URLDecoder

/**
 * Reads `magnet:?xt=urn:btih:<hash>&dn=<name>&tr=<tracker>`. The engine reads the trackers by itself.
 */
internal object MagnetLink {
    const val SCHEME = "magnet:"
    private const val MAX_LENGTH = 64 * 1024
    private const val V1_PREFIX = "urn:btih:"

    // 12 is the kind of hash (SHA-256) and 20 its length
    private const val V2_PREFIX = "urn:btmh:1220"
    private const val SHORT_HASH_LENGTH = 40
    private const val BASE32 = "abcdefghijklmnopqrstuvwxyz234567"
    private val sha1Hex = Regex("[0-9a-f]{40}")
    private val sha1Base32 = Regex("[a-z2-7]{32}")
    private val sha256Hex = Regex("[0-9a-f]{64}")

    fun parse(link: String): TorrentLink.Magnet? {
        if (link.length > MAX_LENGTH || link.any { it.isWhitespace() && it != ' ' }) return null
        val parameters = link.substringAfter('?', "").split('&')
            .map { it.substringBefore('=').lowercase() to it.substringAfter('=', "") }
        val topics = parameters
            // xt.1, xt.2... when there are several of them
            .filter { (key, _) -> key == "xt" || key.startsWith("xt.") }
            .mapNotNull { (_, value) -> decode(value)?.lowercase() }
        val infoHash = topics.firstNotNullOfOrNull(::v2Hash) ?: topics.firstNotNullOfOrNull(::v1Hash) ?: return null
        val name = parameters.firstOrNull { (key, _) -> key == "dn" }
            ?.let { (_, value) -> decode(value) }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        return TorrentLink.Magnet(link.replace(" ", "%20"), infoHash, name)
    }

    private fun v1Hash(topic: String): String? {
        if (!topic.startsWith(V1_PREFIX)) return null
        val hash = topic.removePrefix(V1_PREFIX)
        return when {
            sha1Hex.matches(hash) -> hash
            sha1Base32.matches(hash) -> base32ToHex(hash)
            else -> null
        }
    }

    /**
     * the network only uses the beginning of these longer hashes
     */
    private fun v2Hash(topic: String): String? {
        if (!topic.startsWith(V2_PREFIX)) return null
        return topic.removePrefix(V2_PREFIX).takeIf(sha256Hex::matches)?.take(SHORT_HASH_LENGTH)
    }

    private fun base32ToHex(value: String): String {
        val bits = value.map { BASE32.indexOf(it).toString(2).padStart(5, '0') }.joinToString("")
        return bits.chunked(4).joinToString("") { it.toInt(2).toString(16) }
    }

    private fun decode(value: String): String? = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrNull()
}
