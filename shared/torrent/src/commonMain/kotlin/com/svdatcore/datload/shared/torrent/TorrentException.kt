package com.svdatcore.datload.shared.torrent

import com.svdatcore.core.downloader.exception.DownloadValidationException

/**
 * @property canRetry the same request may succeed a moment later
 */
enum class TorrentFailure(val canRetry: Boolean = false) {
    INVALID_LINK,
    INVALID_TORRENT,

    /**
     * Nobody responded with metadata or connected to start the transfer.
     */
    NO_PEERS(canRetry = true),
    TORRENT_FILE_UNREACHABLE(canRetry = true),
    ALREADY_DOWNLOADING,
    NOTHING_SELECTED,
    DISK_FULL,

    /**
     * an antivirus may hold a file for a moment
     */
    DISK_ERROR(canRetry = true),
    ENGINE_UNAVAILABLE,

    /**
     * the script that chooses the proxy can't be read: connecting directly would show the user's address to strangers
     */
    PROXY_UNKNOWN(canRetry = true),
    UNKNOWN(canRetry = true),
}

class TorrentException(
    val failure: TorrentFailure,
    message: String,
    cause: Throwable? = null,
) : DownloadValidationException(message, cause) {
    override fun isCritical(): Boolean = !failure.canRetry
}
