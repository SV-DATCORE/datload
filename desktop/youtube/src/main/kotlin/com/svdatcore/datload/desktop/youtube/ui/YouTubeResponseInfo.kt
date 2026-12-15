package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.downloader.connection.IResponseInfo
import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import com.svdatcore.datload.desktop.youtube.metadata.YouTubeVideoInfo

class YouTubeResponseInfo(val video: YouTubeVideoInfo) : IResponseInfo {
    override val isSuccessFul: Boolean get() = !video.isLive
    override val requiresAuth: Boolean get() = false
    override val requireBasicAuth: Boolean get() = false
    override val resumeSupport: Boolean get() = true
    override val isWebPage: Boolean get() = false
    override val unsuccessFullException: Throwable? by lazy {
        if (video.isLive) YouTubeException(YouTubeFailure.LIVE, "Live streams can't be downloaded") else null
    }
}
