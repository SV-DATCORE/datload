package com.svdatcore.core.downloader.part

import com.svdatcore.core.downloader.utils.calcPercent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** The piece of the file at [MediaSegment.link] that belongs to the segment. */
@Serializable
data class SegmentByteRange(
    val from: Long,
    val length: Long,
) {
    /** inclusive, as in the headers of a request */
    val to: Long
        get() = from + length - 1
}

@Serializable
data class MediaSegment(
    val segmentIndex: Long,
    val link: String,
    var duration: Double,
    override var isCompleted: Boolean = false,
    var length: Long? = null,
    /** null when the whole file is the segment */
    val byteRange: SegmentByteRange? = null,
    @Transient
    override var current: Long = 0,
) : DownloadPart {

    override fun howMuchProceed() = current

    override fun resetCurrent() {
        current = 0
    }

    @Transient
    override val statusFlow = MutableStateFlow<PartDownloadStatus>(PartDownloadStatus.IDLE)

    override val percent: Int?
        get() = length?.let {
            calcPercent(howMuchProceed(), it)
        }

    override fun getID(): Long {
        return segmentIndex.toLong()
    }

    companion object {
    }
}
