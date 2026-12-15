package com.svdatcore.datload.desktop.youtube.tools

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import okhttp3.coroutines.executeAsync
import java.io.IOException

data class GithubEndpoints(
    val api: String = "https://api.github.com",
    val downloads: String = "https://github.com",
)

data class ReleaseAsset(
    val version: String,
    val link: String,
    val sizeBytes: Long,
    val sha256: String,
)

/**
 * Finds the latest official file of a project together with the checksum GitHub computed for it.
 */
class GithubReleases(
    private val client: OkHttpClient,
    private val endpoints: GithubEndpoints,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val digestPattern = Regex("sha256:([0-9a-f]{64})")

    suspend fun latest(toolPackage: ToolPackage): ReleaseAsset {
        val request = Request.Builder()
            .url("${endpoints.api}/repos/${toolPackage.repository}/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .build()
        val body = client.newCall(request).executeAsync().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub answered ${response.code} for ${toolPackage.repository}")
            withContext(Dispatchers.IO) { readText(response.body, toolPackage) }
        }
        val release = try {
            json.decodeFromString<RawRelease>(body)
        } catch (e: SerializationException) {
            throw IOException("GitHub's answer for ${toolPackage.repository} can't be read", e)
        }
        return toAsset(release, toolPackage)
    }

    private fun readText(body: ResponseBody, toolPackage: ToolPackage): String {
        val source = body.source()
        if (source.request(MAX_ANSWER_BYTES + 1)) {
            throw IOException("GitHub's answer for ${toolPackage.repository} is too long")
        }
        return source.readUtf8()
    }

    private fun toAsset(release: RawRelease, toolPackage: ToolPackage): ReleaseAsset {
        val asset = release.assets.firstOrNull { it.name == toolPackage.assetName }
            ?: throw IOException("${toolPackage.assetName} is missing from the latest ${toolPackage.repository} release")
        val sha256 = digestPattern.matchEntire(asset.digest.orEmpty())?.groupValues?.get(1)
            ?: throw IOException("${toolPackage.assetName} has no checksum")
        if (!asset.link.startsWith("${endpoints.downloads}/${toolPackage.repository}/releases/download/")) {
            throw IOException("Unexpected address for ${toolPackage.assetName}: ${asset.link}")
        }
        return ReleaseAsset(release.tag, asset.link, asset.size, sha256)
    }

    @Serializable
    private data class RawRelease(
        @SerialName("tag_name") val tag: String,
        val assets: List<RawAsset>,
    )

    @Serializable
    private data class RawAsset(
        val name: String,
        val size: Long,
        val digest: String? = null,
        @SerialName("browser_download_url") val link: String,
    )

    private companion object {
        // the longest one is about 200 KB
        const val MAX_ANSWER_BYTES = 5_000_000L
    }
}
