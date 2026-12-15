package com.svdatcore.datload.desktop.youtube.download

import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The application can't slow down the bytes yt-dlp receives, it can only tell each yt-dlp how fast it may go.
 * So the global limit is divided between the videos being downloaded.
 *
 * @param globalLimit bytes per second, 0 for no limit
 * @param settleTime a new limit restarts the transfers, wait until the user has stopped changing it
 */
class SpeedLimits(
    private val globalLimit: Flow<Long>,
    private val settleTime: Duration = 1.seconds,
) {
    private val activeDownloads = MutableStateFlow(0)

    suspend fun <T> share(block: suspend () -> T): T {
        activeDownloads.update { it + 1 }
        try {
            return block()
        } finally {
            activeDownloads.update { it - 1 }
        }
    }

    @OptIn(FlowPreview::class)
    fun limitFor(itemLimit: Flow<Long>): Flow<Long> {
        var isFirst = true
        return combine(itemLimit, globalLimit, activeDownloads) { item, global, count ->
            val part = if (global > 0) (global / count.coerceAtLeast(1)).coerceAtLeast(1) else 0
            listOf(item, part).filter { it > 0 }.minOrNull() ?: 0
        }
            .distinctUntilChanged()
            .debounce { if (isFirst) 0.milliseconds.also { isFirst = false } else settleTime }
            .distinctUntilChanged()
    }
}
