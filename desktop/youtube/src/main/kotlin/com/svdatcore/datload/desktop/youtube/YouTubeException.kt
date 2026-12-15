package com.svdatcore.datload.desktop.youtube

import com.svdatcore.core.downloader.exception.DownloadValidationException

/**
 * @property canRetry the same request may succeed a moment later
 */
enum class YouTubeFailure(val canRetry: Boolean = false) {
    INVALID_LINK,
    UNAVAILABLE,
    PRIVATE,
    AGE_RESTRICTED,
    BOT_CHECK,
    GEO_BLOCKED,
    FORMAT_UNAVAILABLE,
    LIVE,
    PROTECTED,
    DISK_FULL,
    NETWORK(canRetry = true),
    CONVERSION,
    MISSING_COMPONENTS,
    COMPONENT_BLOCKED,
    UNKNOWN(canRetry = true),
}

class YouTubeException(
    val failure: YouTubeFailure,
    message: String,
    cause: Throwable? = null,
) : DownloadValidationException(message, cause) {
    override fun isCritical(): Boolean = !failure.canRetry
}
