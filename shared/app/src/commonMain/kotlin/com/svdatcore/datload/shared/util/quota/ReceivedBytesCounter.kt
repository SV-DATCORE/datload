package com.svdatcore.datload.shared.util.quota

/** Counts what the downloads receive, whatever their kind, from what they have on the disk. */
class ReceivedBytesCounter {
    private var sizes = emptyMap<Long, Long>()
    private var received = 0L

    /** Starts again: what the downloads have now was received before. */
    @Synchronized
    fun forget() {
        sizes = emptyMap()
        received = 0
    }

    /** @param size what this download already had, it was received before */
    @Synchronized
    fun onStarting(id: Long, size: Long) {
        if (id !in sizes) sizes = sizes + (id to size)
    }

    @Synchronized
    fun onSizes(newSizes: Map<Long, Long>) {
        received += newSizes.entries.sumOf { (id, size) -> receivedBy(id, size) }
        sizes = sizes + newSizes
    }

    /** a small file can be complete before its size is ever asked */
    @Synchronized
    fun onCompleted(id: Long, size: Long) {
        received += receivedBy(id, size)
        sizes = sizes - id
    }

    @Synchronized
    fun onRemoved(id: Long) {
        sizes = sizes - id
    }

    /** What was received since the last call. */
    @Synchronized
    fun take(): Long = received.also { received = 0 }

    private fun receivedBy(id: Long, size: Long): Long {
        val before = sizes[id] ?: return 0
        // a smaller size only means that something will be received again, and it is counted when it arrives: an unfinished
        // segment of a video is dropped by a pause, a damaged piece of a torrent is refused
        return (size - before).coerceAtLeast(0)
    }
}
