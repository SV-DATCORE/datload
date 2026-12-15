package com.svdatcore.datload.desktop.youtube.ytdlp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

internal object InfoFile {
    private const val PAGE = "webpage_url"
    private const val ORIGINAL = "original_url"

    /**
     * When a download fails yt-dlp starts again from the page address of its info file: it would go back to the servers
     * that do not answer, behind the back of the application. The address stays under a name it does not use for that.
     */
    fun withoutPageAddress(json: String): String {
        val root = Json.parseToJsonElement(json) as? JsonObject ?: return json
        val page = root[PAGE] ?: return json
        return JsonObject(mapOf(ORIGINAL to page) + root - PAGE).toString()
    }
}
