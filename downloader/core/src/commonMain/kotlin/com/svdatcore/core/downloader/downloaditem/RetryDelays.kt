package com.svdatcore.core.downloader.downloaditem

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * How long a download waits before it starts again after an error.
 * A short problem must not cost time, but the network may also need a minute to come back: with equal waits, all the
 * allowed tries would be used before that.
 */
internal object RetryDelays {
    private val delays = listOf(3, 3, 10, 30, 60).map { it.seconds }

    /** @param failures how many times in a row nothing was received */
    fun after(failures: Int): Duration = delays[failures.coerceIn(delays.indices)]
}
