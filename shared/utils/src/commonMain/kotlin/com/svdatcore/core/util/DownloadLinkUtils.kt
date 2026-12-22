package com.svdatcore.core.util

/** The links that can be downloaded as a file: `http`, `https` and `ftp`. */
object DownloadLinkUtils {
    fun isValidLink(link: String): Boolean = HttpUrlUtils.isValidUrl(link) || FtpLink.parse(link) != null

    fun extractNameFromLink(link: String): String? =
        FtpLink.parse(link)?.fileName ?: HttpUrlUtils.extractNameFromLink(link)

    fun getHost(link: String): String? = FtpLink.parse(link)?.host ?: HttpUrlUtils.getHost(link)
}
