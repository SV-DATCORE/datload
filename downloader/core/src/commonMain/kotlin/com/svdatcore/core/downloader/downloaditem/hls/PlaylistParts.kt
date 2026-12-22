package com.svdatcore.core.downloader.downloaditem.hls

import com.svdatcore.core.downloader.part.MediaSegment
import com.svdatcore.core.downloader.part.SegmentByteRange
import com.svdatcore.core.util.HttpUrlUtils
import io.lindstrom.m3u8.model.ByteRange
import io.lindstrom.m3u8.model.MediaPlaylist
import io.lindstrom.m3u8.model.SegmentMap
import kotlin.jvm.optionals.getOrNull

/**
 * Everything to download to make the file, in the order of the file.
 *
 * The segments of an fMP4 stream can't be read without the initialization segment, so it comes first.
 */
internal fun MediaPlaylist.toDownloadParts(): List<MediaSegment> {
    val initialization = initializationSegments().firstOrNull()?.let {
        MediaSegment(
            segmentIndex = 0,
            link = it.uri(),
            duration = 0.0,
            byteRange = it.byteRange().getOrNull()?.startingAt(0),
        )
    }
    return (listOfNotNull(initialization) + contentSegments())
        .mapIndexed { index, part -> part.copy(segmentIndex = mediaSequence() + index) }
}

/** The same parts, whose links do not depend on the address of the playlist anymore. */
internal fun List<MediaSegment>.withLinksFrom(playlistUrl: String): List<MediaSegment> {
    val address = HttpUrlUtils.createURL(playlistUrl)
    return map { part ->
        address.resolve(part.link)?.let { part.copy(link = it.toString()) } ?: part
    }
}

/**
 * The parts of a new playlist of the same video, whose links replace the ones of this list. What is already downloaded
 * is kept.
 *
 * When a part is not the same in both lists, it is another video or another quality: nothing can be kept.
 */
internal fun List<MediaSegment>.updatedTo(newParts: List<MediaSegment>): List<MediaSegment> {
    val currentParts = associateBy { it.segmentIndex }
    val isSameVideo = newParts.all { new ->
        val current = currentParts[new.segmentIndex]
        current == null || (current.duration == new.duration && current.byteRange == new.byteRange)
    }
    if (!isSameVideo) return newParts
    return newParts.map { new ->
        currentParts[new.segmentIndex]
            ?.takeIf { it.isCompleted }
            ?.copy(link = new.link)
            ?: new
    }
}

/** True when only the links are different: it is the same playlist, read again. */
internal fun List<MediaSegment>.hasSameSegmentsAs(other: List<MediaSegment>): Boolean {
    return map { it.withoutLink() } == other.map { it.withoutLink() }
}

private fun MediaSegment.withoutLink() = Triple(segmentIndex, duration, byteRange)

/** The different initialization segments of the playlist: a single file can only have one. */
internal fun MediaPlaylist.initializationSegments(): List<SegmentMap> {
    return mediaSegments().mapNotNull { it.segmentMap().getOrNull() }.distinct()
}

private fun MediaPlaylist.contentSegments(): List<MediaSegment> {
    return buildList {
        mediaSegments().forEach { segment ->
            // a piece without start follows the previous piece of the same file
            val defaultStart = lastOrNull()
                ?.takeIf { it.link == segment.uri() }
                ?.byteRange?.let { it.from + it.length }
                ?: 0
            add(
                MediaSegment(
                    segmentIndex = 0,
                    link = segment.uri(),
                    duration = segment.duration(),
                    byteRange = segment.byteRange().getOrNull()?.startingAt(defaultStart),
                )
            )
        }
    }
}

private fun ByteRange.startingAt(defaultStart: Long) = SegmentByteRange(
    from = offset().getOrNull() ?: defaultStart,
    length = length(),
)
