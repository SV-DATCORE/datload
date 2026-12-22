package com.svdatcore.datload.android.pages.browser

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed class SearchEngines(
    val baseUrl: String,
    val query: String,
    val home: String = baseUrl,
) {
    fun createSearchUrl(textToSearch: String): String {
        return buildSearchUrl(baseUrl, query, textToSearch)
    }

    data object DuckDuckGo : SearchEngines(
        baseUrl = "https://duckduckgo.com/",
        query = "q",
    )

    companion object {
        private fun buildSearchUrl(
            baseUrl: String,
            queryParam: String,
            query: String
        ): String {
            val encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8.toString())
            return "$baseUrl?$queryParam=$encodedQuery"
        }
    }
}
