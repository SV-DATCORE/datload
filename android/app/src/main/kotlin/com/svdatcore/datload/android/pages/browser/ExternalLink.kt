package com.svdatcore.datload.android.pages.browser

import android.content.Intent
import android.net.Uri
import com.svdatcore.core.util.HttpUrlUtils

/**
 * Where a link that is not a web page may lead.
 *
 * @property app what to open outside the browser, or null when the page has no right to it
 * @property fallbackUrl the web page to show instead when no app opens
 */
internal class ExternalLink(
    val app: Intent?,
    val fallbackUrl: String?,
)

/**
 * The link is written by the page, or by an ad in one of its frames. Datload would be the one that opens it, so without
 * these limits it could reach the private screens of Datload, and silently start a download.
 *
 * - only the screens that their app opens to the web can be reached
 * - nothing opens without a tap, a frame is told about these links as soon as it loads
 * - a frame can not replace the page around it, nor run a script there
 */
internal fun externalLinkOf(
    url: String,
    isForMainFrame: Boolean,
    hasGesture: Boolean,
): ExternalLink {
    val intent = if (url.startsWith("intent://")) {
        runCatching { Intent.parseUri(url, Intent.URI_INTENT_SCHEME) }.getOrNull()
            ?: return ExternalLink(app = null, fallbackUrl = null)
    } else {
        Intent(Intent.ACTION_VIEW, Uri.parse(url))
    }
    intent.addCategory(Intent.CATEGORY_BROWSABLE)
    intent.component = null
    intent.selector = null
    val mayOpenApp = hasGesture && intent.data?.scheme?.lowercase() !in schemesForThisBrowserOnly
    return ExternalLink(
        app = intent.takeIf { mayOpenApp },
        fallbackUrl = intent.getStringExtra("browser_fallback_url")
            ?.takeIf { isForMainFrame && HttpUrlUtils.isValidUrl(it) },
    )
}

// some browsers accept these from the web, but they only mean something for the files and the page they come from
private val schemesForThisBrowserOnly = setOf("file", "content", "about", "javascript", "data", "blob")
