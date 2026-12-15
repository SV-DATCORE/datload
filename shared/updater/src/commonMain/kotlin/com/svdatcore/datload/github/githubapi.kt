package com.svdatcore.datload.github

import com.svdatcore.core.util.await
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class Asset(
    @SerialName("name")
    val name: String,
    @SerialName("browser_download_url")
    val downloadLink: String,
    /** computed by GitHub, like `sha256:<64 hexadecimal digits>` */
    @SerialName("digest")
    val digest: String? = null,
)

@Serializable
data class Release(
    @SerialName("tag_name")
    val version: String,
    @SerialName("body")
    val body: String? = null,
    @SerialName("assets")
    val assets: List<Asset>,
)

class GithubApi(
    private val owner: String,
    private val repo: String,
    private val client: OkHttpClient,
) {
    val json = Json {
        ignoreUnknownKeys = true
    }

    /** @return null when the project has no release yet */
    suspend fun getLatestReleases(): Release? {
        val response = client.newCall(
            Request.Builder()
                .url("https://api.github.com/repos/${owner}/${repo}/releases/latest")
                .build()
        ).await()
        response.use {
            if (response.code == HTTP_NOT_FOUND) {
                return null
            }
            check(response.isSuccessful) { "GitHub can't give the latest release: HTTP ${response.code}" }
            val release = json.decodeFromString<Release>(
                requireNotNull(response.body) {
                    "response.body is null"
                }.string()
            )
            return release
        }
    }

    private companion object {
        const val HTTP_NOT_FOUND = 404
    }
}
