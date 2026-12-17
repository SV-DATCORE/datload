package com.svdatcore.core.downloader.exception

import java.io.IOException

class UnSuccessfulResponseException(val code: Int, val msg: String) : IOException(
    "$code | $msg"
) {
    /** what servers answer when there are too many connections */
    val isServerBusy: Boolean get() = code in TOO_MANY_CONNECTIONS_CODES

    /** the link is wrong or has expired: servers don't agree on the code, it can be 400, 401, 403, 404, 410... */
    val isLinkRefused: Boolean get() = code in 400..499 && !isServerBusy

    private companion object {
        val TOO_MANY_CONNECTIONS_CODES = setOf(429, 503, 509)
    }
}
