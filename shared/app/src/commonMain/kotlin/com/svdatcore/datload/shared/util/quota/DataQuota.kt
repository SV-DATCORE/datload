package com.svdatcore.datload.shared.util.quota

import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.hours

/** The downloads which were stopped because of the quota, and which start again with the next period. */
@Serializable
data class HeldDownloads(
    val ids: Set<Long> = emptySet(),
    val queueIds: Set<Long> = emptySet(),
) {
    val isEmpty: Boolean get() = ids.isEmpty() && queueIds.isEmpty()

    operator fun plus(other: HeldDownloads) = HeldDownloads(ids + other.ids, queueIds + other.queueIds)
}

/**
 * No more than [maxBytes] every [periodHours] hours.
 *
 * @param periodStart the moment of the first byte of the period, a period without any download never begins
 */
@Serializable
data class DataQuota(
    val isEnabled: Boolean = false,
    val maxBytes: Long = DEFAULT_MAX_BYTES,
    val periodHours: Int = DEFAULT_PERIOD_HOURS,
    val periodStart: Long? = null,
    val receivedBytes: Long = 0,
    val held: HeldDownloads = HeldDownloads(),
) {
    /** the moment from which the count starts again */
    val periodEnd: Long? get() = periodStart?.plus(periodHours.hours.inWholeMilliseconds)

    private fun isPeriodOver(now: Long): Boolean {
        val start = periodStart ?: return false
        // when the clock of the computer goes back, the period could last for years
        return now < start || now >= start + periodHours.hours.inWholeMilliseconds
    }

    fun receive(bytes: Long, now: Long): DataQuota {
        val current = if (isPeriodOver(now)) copy(periodStart = null, receivedBytes = 0) else this
        if (bytes <= 0) return current
        return current.copy(
            periodStart = current.periodStart ?: now,
            receivedBytes = current.receivedBytes + bytes,
        )
    }

    fun isReached(now: Long): Boolean = isEnabled && !isPeriodOver(now) && receivedBytes >= maxBytes

    companion object {
        const val DEFAULT_MAX_BYTES = 5L * 1024 * 1024 * 1024
        const val MIN_MAX_BYTES = 1024L * 1024
        const val DEFAULT_PERIOD_HOURS = 24
        const val MAX_PERIOD_HOURS = 31 * 24
    }
}
