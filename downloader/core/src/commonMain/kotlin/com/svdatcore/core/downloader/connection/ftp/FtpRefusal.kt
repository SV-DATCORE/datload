package com.svdatcore.core.downloader.connection.ftp

import java.io.IOException

/** The server has answered, but it does not give the file. */
internal class FtpRefusal(val replyCode: Int, val replyText: String) : IOException("$replyCode | $replyText") {
    /** The HTTP status with the same meaning, because it decides of what the engine does next. */
    val httpStatus: Int
        get() = when {
            replyCode == SERVICE_NOT_AVAILABLE || isAboutTooManyConnections() -> 503
            replyCode in ACCOUNT_REQUIRED -> 401
            replyCode == FILE_UNAVAILABLE -> 404
            replyCode in 400..499 -> 503
            else -> 502
        }

    /** some servers use the code of a wrong password for that */
    private fun isAboutTooManyConnections(): Boolean =
        replyCode in ACCOUNT_REQUIRED && TOO_MANY_CONNECTIONS.containsMatchIn(replyText)

    private companion object {
        const val SERVICE_NOT_AVAILABLE = 421
        const val FILE_UNAVAILABLE = 550
        val ACCOUNT_REQUIRED = setOf(430, 530, 532)
        val TOO_MANY_CONNECTIONS = Regex("too many|maximum|already connected|limit", RegexOption.IGNORE_CASE)
    }
}
