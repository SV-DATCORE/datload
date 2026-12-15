package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.util.flow.combineStateFlows
import com.svdatcore.core.util.flow.mapStateFlow
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloadCredentials
import com.svdatcore.datload.desktop.youtube.format.YouTubeFileName
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormatOptions
import com.svdatcore.datload.desktop.youtube.link.YouTubeLink
import com.svdatcore.datload.desktop.youtube.metadata.YouTubeVideoInfo
import com.svdatcore.datload.desktop.youtube.ytdlp.YouTubeEngine
import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.LinkChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Every change of the credentials leads to a new check, even when only the format is different.
 * What is known about the video is kept during that time.
 */
class YouTubeLinkChecker(
    initialCredentials: YouTubeDownloadCredentials,
    private val engine: YouTubeEngine,
) : LinkChecker<YouTubeDownloadCredentials, YouTubeResponseInfo, DownloadSize.Bytes>(initialCredentials) {
    private data class KnownVideo(val info: YouTubeVideoInfo, val options: YouTubeFormatOptions)

    private val knownVideo = MutableStateFlow<KnownVideo?>(null)
    val video: StateFlow<YouTubeVideoInfo?> = knownVideo.mapStateFlow { it?.info }
    val formatOptions: StateFlow<YouTubeFormatOptions?> = knownVideo.mapStateFlow { it?.options }

    private var namedVideoId: String? = initialCredentials.videoId()
    private val _suggestedName = MutableStateFlow(placeholderFor(initialCredentials))

    /**
     * Only changes with the video: each value replaces the name on the screen, which the user may have edited.
     */
    override val suggestedName: StateFlow<String?> = _suggestedName.asStateFlow()

    override val downloadSize: StateFlow<DownloadSize.Bytes?> = combineStateFlows(
        knownVideo,
        credentials,
    ) { known, credentials ->
        known?.options?.estimateSize(credentials.format)?.let(DownloadSize::Bytes)
    }

    override fun infoUpdated(responseInfo: YouTubeResponseInfo?) {
        val current = credentials.value
        val videoId = current.videoId()
        val info = responseInfo?.video?.takeIf { it.videoId == videoId }
        if (videoId != namedVideoId) {
            namedVideoId = videoId
            _suggestedName.value = placeholderFor(current)
        }
        if (info != null && info.videoId != knownVideo.value?.info?.videoId) {
            _suggestedName.value = YouTubeFileName.create(info.title, current.format)
        }
        when {
            info != null -> knownVideo.value = KnownVideo(info, YouTubeFormatOptions(info))
            knownVideo.value?.info?.videoId != videoId -> knownVideo.value = null
        }
    }

    override suspend fun actualCheck(credentials: YouTubeDownloadCredentials): YouTubeResponseInfo {
        return YouTubeResponseInfo(engine.fetchInfo(credentials.requireYouTubeLink()))
    }

    private companion object {
        fun YouTubeDownloadCredentials.videoId(): String? = YouTubeLink.parse(link)?.videoId

        fun placeholderFor(credentials: YouTubeDownloadCredentials): String? {
            return credentials.videoId()?.let { YouTubeFileName.placeholder(it, credentials.format) }
        }
    }
}
