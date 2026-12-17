package com.svdatcore.core.downloader.part

import com.svdatcore.core.downloader.DownloadSettings
import kotlin.time.Duration
import kotlin.time.DurationUnit

/** What a connection could leave to another one. */
internal data class SplitCandidate<T>(
    val owner: T,
    val shareableBytes: Long,
    /** null when it is not known yet */
    val bytesPerSecond: Long?,
)

internal data class SplitPlan<T>(
    val owner: T,
    /** the share that the current connection keeps, so that both end at the same time */
    val keptShare: Double,
    val minNewPartSize: Long,
)

/**
 * Chooses the part which a free connection can help.
 *
 * The end of a download only depends on its slowest connection: the one that still needs the longest time is helped
 * first, and it leaves more than a half when the others are faster than it.
 */
internal object SplitPlanner {
    private const val SLOW_PART_SECONDS = 1.0
    private const val MIN_SLOW_PART_SIZE = 32 * 1024L
    private const val MAX_KEPT_SHARE = 0.5

    /**
     * @param expectedSpeed the speed of an ordinary connection of this download, null when it is unknown
     * @param answerTime how long the server takes to answer a new connection: the part may end before that
     * @return the possible plans, from the most useful to the least one
     */
    fun <T> plan(
        candidates: List<SplitCandidate<T>>,
        expectedSpeed: Long?,
        minPartSize: Long,
        answerTime: Duration = Duration.ZERO,
    ): List<SplitPlan<T>> {
        // the default size is made for ordinary connections, but another one was chosen by the user
        val slowPartMinSize = when (minPartSize) {
            DownloadSettings.DEFAULT_MIN_PART_SIZE -> MIN_SLOW_PART_SIZE
            else -> minPartSize
        }
        return candidates
            .filter { it.shareableBytes > 0 }
            .filter { isWorthIt(it, expectedSpeed, answerTime) }
            .map { it to remainingSeconds(it, expectedSpeed) }
            .sortedWith(
                compareByDescending<Pair<SplitCandidate<T>, Double>> { it.second }
                    .thenByDescending { it.first.shareableBytes }
            )
            .map { (candidate, seconds) ->
                SplitPlan(
                    owner = candidate.owner,
                    keptShare = keptShare(candidate.bytesPerSecond, expectedSpeed),
                    minNewPartSize = if (seconds >= SLOW_PART_SECONDS) slowPartMinSize else minPartSize,
                )
            }
    }

    private fun <T> isWorthIt(candidate: SplitCandidate<T>, expectedSpeed: Long?, answerTime: Duration): Boolean {
        if (expectedSpeed == null || expectedSpeed <= 0) return true
        val newPartSize = candidate.shareableBytes * (1 - keptShare(candidate.bytesPerSecond, expectedSpeed))
        val secondsWithHelp = answerTime.toDouble(DurationUnit.SECONDS) + newPartSize / expectedSpeed
        return secondsWithHelp < remainingSeconds(candidate, expectedSpeed)
    }

    private fun <T> remainingSeconds(candidate: SplitCandidate<T>, expectedSpeed: Long?): Double {
        // without any speed, the biggest part is the longest one
        val speed = candidate.bytesPerSecond ?: expectedSpeed ?: return 0.0
        return candidate.shareableBytes.toDouble() / speed.coerceAtLeast(1)
    }

    private fun keptShare(speed: Long?, expectedSpeed: Long?): Double {
        if (speed == null || expectedSpeed == null || expectedSpeed <= 0) return MAX_KEPT_SHARE
        return (speed.toDouble() / (speed + expectedSpeed)).coerceAtMost(MAX_KEPT_SHARE)
    }
}
