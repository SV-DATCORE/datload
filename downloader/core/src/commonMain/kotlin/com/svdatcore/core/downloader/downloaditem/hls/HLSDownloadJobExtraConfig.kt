package com.svdatcore.core.downloader.downloaditem.hls

import io.lindstrom.m3u8.model.MediaPlaylist
import com.svdatcore.core.downloader.downloaditem.DownloadJobExtraConfig

data class HLSDownloadJobExtraConfig(
    val hlsManifest: MediaPlaylist? = null
) : DownloadJobExtraConfig
