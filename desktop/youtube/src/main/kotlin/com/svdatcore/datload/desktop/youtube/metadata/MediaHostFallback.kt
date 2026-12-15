package com.svdatcore.datload.desktop.youtube.metadata

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * YouTube often serves its files from a cache hosted by the user's internet provider.
 * When that cache is down the official player moves to the backup server announced in the same address,
 * yt-dlp does not: it would wait for a server that never answers.
 */
class MediaHostFallback(
    private val isReachable: (host: String) -> Boolean,
) {
    fun apply(infoJson: String): String {
        val root = Json.parseToJsonElement(infoJson) as? JsonObject ?: return infoJson
        val formats = root["formats"] as? JsonArray ?: return infoJson
        val replacements = formats
            .mapNotNull { (it as? JsonObject)?.mediaUrl() }
            .distinctBy { it.host }
            .mapNotNull(::findReplacement)
            .toMap()
        if (replacements.isEmpty()) return infoJson
        val newFormats = formats.map { format ->
            val url = (format as? JsonObject)?.mediaUrl()
            val replacement = url?.let { replacements[it.host] }
            if (format !is JsonObject || replacement == null) format else format.withHost(url.host, replacement)
        }
        // yt-dlp chooses the streams again when it loads the file
        val choicesMadeWithOldHosts = setOf("requested_formats", "requested_downloads", "url")
        return JsonObject(root - choicesMadeWithOldHosts + ("formats" to JsonArray(newFormats))).toString()
    }

    private fun findReplacement(url: HttpUrl): Pair<String, String>? {
        val backups = backupHosts(url)
        if (backups.isEmpty() || isReachable(url.host)) return null
        return backups.firstOrNull(isReachable)?.let { url.host to it }
    }

    private fun backupHosts(url: HttpUrl): List<String> {
        val server = url.queryParameter("fvip")?.toIntOrNull() ?: return emptyList()
        return url.queryParameter("mn").orEmpty().split(',')
            .filter(nodeName::matches)
            .map { "rr$server---$it$MEDIA_DOMAIN" }
            .filter { it.substringAfter("---") != url.host.substringAfter("---") }
    }

    private fun JsonObject.mediaUrl(): HttpUrl? {
        return (get("url") as? JsonPrimitive)?.contentOrNull
            ?.toHttpUrlOrNull()
            ?.takeIf { it.isHttps && mediaHost.matches(it.host) }
    }

    private fun JsonObject.withHost(old: String, new: String): JsonObject {
        val url = (getValue("url") as JsonPrimitive).content
        return JsonObject(this + ("url" to JsonPrimitive(url.replaceFirst("//$old", "//$new"))))
    }

    private companion object {
        const val MEDIA_DOMAIN = ".googlevideo.com"
        val nodeName = Regex("sn-[a-z0-9-]+")
        val mediaHost = Regex("""rr?\d+---sn-[a-z0-9-]+\.googlevideo\.com""")
    }
}
