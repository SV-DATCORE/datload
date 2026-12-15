package com.svdatcore.datload.shared.util.extractors.linkextractor

import com.svdatcore.datload.integration.model.AddDownloadOptionsFromIntegration
import com.svdatcore.datload.integration.model.AddDownloadsFromIntegration
import com.svdatcore.datload.shared.BuildConfig
import com.eygraber.uri.Uri
import com.eygraber.uri.toKmpUri
import com.svdatcore.core.util.ifThen
import com.svdatcore.core.util.toUnstrictBoolean
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64

object AppDeepLink {
    const val scheme = BuildConfig.DEEPLINK_SCHEME
    fun isAppDeepLink(deepLink: String): Boolean {
        return deepLink.startsWith("$scheme://", ignoreCase = true)
    }

    fun parseDeepLink(deepLink: String): Uri {
        return deepLink.toKmpUri()
    }
}

object AddDownloadDeepLink {
    private const val prefix = "${AppDeepLink.scheme}://add"

    fun isValidDeepLink(deepLink: String): Boolean {
        return deepLink.startsWith(prefix)
    }


    fun extractRequest(json: Json, uriString: String): AddDownloadsFromIntegration? {
        if (!isValidDeepLink(uriString)) {
            return null
        }
        return runCatching {
            val uri = AppDeepLink.parseDeepLink(uriString)
            val isBase64 = uri.getQueryParameter("b64").toUnstrictBoolean()
            val data = requireNotNull(uri.getQueryParameter("data")) {
                "data query string is missing!"
            }
            val jsonString = data.ifThen(isBase64) {
                Base64.decode(this).toString(Charsets.UTF_8)
            }
            AddDownloadsFromIntegration.createFromRequest(json, jsonString)
                // every website can contain such a link: the user must always see what it downloads
                .copy(options = AddDownloadOptionsFromIntegration())
        }.onFailure {
            it.printStackTrace()
        }.getOrNull()
    }
}
