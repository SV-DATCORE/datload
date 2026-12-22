package com.svdatcore.datload.automatic

import com.svdatcore.core.util.logger.appLogger
import com.svdatcore.datload.UpdateManager
import kotlinx.coroutines.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

/**
 * Finds the new versions by itself and shows them to the user, for the systems where the user has to accept each
 * installation, like Android.
 */
class UpdateReminder(
    private val updateManager: UpdateManager,
    private val isEnabled: () -> Boolean,
    private val history: UpdateHistory,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private var lastCheck: Long? = null

    /** Must be called each time that the user comes to the app. */
    suspend fun proposeNewVersion() {
        if (!isEnabled() || !updateManager.isUpdateSupported()) return
        if (lastCheck.isWithin(CHECK_INTERVAL)) return
        try {
            val update = updateManager.findUpdate()
            lastCheck = now()
            if (update == null) return
            val version = update.version.toString()
            if (history.last()?.takeIf { it.version == version }?.time.isWithin(REMINDER_INTERVAL)) return
            history.addAttemptFor(version, now())
            updateManager.propose(update)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // no network most of the time, the user has asked for nothing and must not be disturbed
            appLogger.w(throwable = e) { "The new versions can't be checked" }
        }
    }

    /** A date in the future comes from a clock that was moved back: it must not silence the reminder for years. */
    private fun Long?.isWithin(interval: Duration): Boolean {
        if (this == null) return false
        return (now() - this).milliseconds in Duration.ZERO..<interval
    }

    companion object {
        val CHECK_INTERVAL = 6.hours
        val REMINDER_INTERVAL = 1.days
    }
}
