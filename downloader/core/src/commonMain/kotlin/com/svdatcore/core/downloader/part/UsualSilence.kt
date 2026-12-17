package com.svdatcore.core.downloader.part

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Some servers prepare each file when it is asked, and are silent during that time. What is learned with a part is used
 * for the next ones: otherwise each of them would be cut and asked again.
 */
internal class UsualSilence {
    /** how long a connection may say nothing before it is replaced */
    @Volatile
    var limit: Duration = MIN_SILENCE_LIMIT
        private set

    /** @param longestWait zero when nothing was asked, for example for a part which is already on the disk */
    @Synchronized
    fun onLongestWait(longestWait: Duration) {
        if (longestWait == Duration.ZERO) return
        // a problem of the network is forgotten after some parts
        limit = maxOf(limit / 2, longestWait * 2).coerceIn(MIN_SILENCE_LIMIT, MAX_SILENCE_LIMIT)
    }

    private companion object {
        val MAX_SILENCE_LIMIT = 30.seconds
    }
}
