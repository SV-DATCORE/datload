package com.svdatcore.core.downloader.downloaditem.hls

import java.io.File
import java.io.RandomAccessFile
import kotlin.math.roundToLong

private const val BOX_HEADER_SIZE = 8L
private const val UNKNOWN_DURATION_32 = 0xFFFFFFFFL
private const val UNKNOWN_DURATION_64 = -1L

/** A box is a piece of an MP4 file. [start] and [end] are the positions of its content. */
private class Mp4Box(val type: String, val start: Long, val end: Long)

/**
 * Writes the length of the film in the header of a fragmented MP4 that does not have it.
 *
 * Streams leave it empty because their playlist tells it. Without it, many players, such as the one of Windows,
 * show no length and can't move forward in the film.
 * Other files are left alone, and the size of the file never changes.
 */
internal fun writeMp4Duration(file: File, seconds: Double) {
    // it comes from the playlist of the website
    if (!seconds.isFinite()) return
    RandomAccessFile(file, "rw").use { mp4 ->
        val movie = mp4.findBox("moov", 0, mp4.length()) ?: return
        val header = mp4.findBox("mvhd", movie.start, movie.end) ?: return
        mp4.seek(header.start)
        val isLong = when (mp4.readByte().toInt()) {
            0 -> false
            1 -> true
            else -> return
        }
        // the version and the flags, then two dates
        val timeScalePosition = header.start + 4 + if (isLong) 16 else 8
        val durationPosition = timeScalePosition + 4
        if (durationPosition + (if (isLong) 8 else 4) > header.end) return

        mp4.seek(timeScalePosition)
        val timeScale = mp4.readUnsignedInt()
        val known = if (isLong) mp4.readLong() else mp4.readUnsignedInt()
        val unknown = if (isLong) UNKNOWN_DURATION_64 else UNKNOWN_DURATION_32
        val duration = (seconds * timeScale).roundToLong()
        val isKnown = known != 0L && known != unknown
        if (isKnown || duration <= 0 || (!isLong && duration >= UNKNOWN_DURATION_32)) return

        mp4.seek(durationPosition)
        if (isLong) mp4.writeLong(duration) else mp4.writeInt(duration.toInt())
    }
}

private fun RandomAccessFile.findBox(type: String, from: Long, to: Long): Mp4Box? {
    var position = from
    while (position + BOX_HEADER_SIZE <= to) {
        val box = readBox(position, to) ?: return null
        if (box.type == type) return box
        position = box.end
    }
    return null
}

/** Null when there is no valid box there, which means that the file is something else or is damaged. */
private fun RandomAccessFile.readBox(position: Long, limit: Long): Mp4Box? {
    seek(position)
    val shortSize = readUnsignedInt()
    val type = ByteArray(4).also(::readFully).toString(Charsets.ISO_8859_1)
    // 1 means that the real size comes after the type
    val hasLongSize = shortSize == 1L
    if (hasLongSize && position + 2 * BOX_HEADER_SIZE > limit) return null
    val size = if (hasLongSize) readLong() else shortSize
    val headerSize = if (hasLongSize) 2 * BOX_HEADER_SIZE else BOX_HEADER_SIZE
    if (size < headerSize || size > limit - position) return null
    return Mp4Box(type, start = position + headerSize, end = position + size)
}

private fun RandomAccessFile.readUnsignedInt(): Long = readInt().toLong() and 0xFFFFFFFFL
