package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.downloader.connection.IResponseInfo
import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadata

/**
 * @property link the one that led to this torrent
 */
class TorrentResponseInfo(val link: String, val metadata: TorrentMetadata) : IResponseInfo {
    override val isSuccessFul: Boolean get() = true
    override val requiresAuth: Boolean get() = false
    override val requireBasicAuth: Boolean get() = false
    override val resumeSupport: Boolean get() = true
    override val isWebPage: Boolean get() = false
    override val unsuccessFullException: Throwable? get() = null
}
