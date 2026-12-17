package com.svdatcore.core.downloader.part

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * the base interface for any downloader that may have parts
 * it is saved into storage for future resuming support
 */
@Serializable
sealed interface Parts {
    fun clone(): Parts
}

/**
 * this type is used for downloaders that split download into multiple byte ranges,
 * like http
 */
@SerialName("ranges")
@Serializable
data class RangedParts(
    val list: List<RangedPart>
) : Parts {
    override fun clone(): Parts {
        return copy()
    }
}

/**
 * this type is used for downloaders that contains multiple links to download like hls
 */
@SerialName("mediaSegments")
@Serializable
data class MediaSegments(
    val list: List<MediaSegment>,
    /** where the [list] comes from, null when it was saved by an older version */
    val playlistLink: String? = null,
) : Parts {
    override fun clone(): Parts {
        return copy()
    }
}
