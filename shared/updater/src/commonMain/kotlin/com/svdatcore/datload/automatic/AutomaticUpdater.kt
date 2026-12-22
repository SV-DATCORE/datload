package com.svdatcore.datload.automatic

import com.svdatcore.core.util.logger.appLogger
import com.svdatcore.datload.UpdateManager
import com.svdatcore.datload.updateapplier.AfterUpdate
import com.svdatcore.datload.updateapplier.InstallationResult
import com.svdatcore.datload.updateapplier.ReadyUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Keeps the app up to date without the user: finds the new versions, downloads them, and installs them when nobody
 * needs the app, or when the user quits it.
 *
 * @param canRestartNow false as long as the user would notice a restart, or lose something with it
 */
class AutomaticUpdater(
    private val updateManager: UpdateManager,
    private val isEnabled: Flow<Boolean>,
    private val history: UpdateHistory,
    private val now: () -> Long = System::currentTimeMillis,
    private val canRestartNow: () -> Boolean,
) {
    private val _readyUpdate = MutableStateFlow<ReadyUpdate?>(null)

    /** the version that only waits for the right moment */
    val readyUpdate = _readyUpdate.asStateFlow()
    private var isProposed = false

    /** whoever comes second waits: leaving the app in the middle of an installation would cut it */
    private val oneInstallation = Mutex()

    @Volatile
    private var isQuitting = false

    suspend fun run() {
        if (!updateManager.isUpdateSupported()) return
        isEnabled.collectLatest { enabled ->
            if (enabled) keepUpToDate() else _readyUpdate.value = null
        }
    }

    /** Must be called at the end of the app, when nothing is left to save. */
    suspend fun installOnQuit() {
        // an installation that would open the app again is given up, for one that leaves it closed
        isQuitting = true
        try {
            withTimeoutOrNull(QUIT_TIMEOUT) { install(AfterUpdate.StayClosed) { true } }
        } finally {
            isQuitting = false
        }
    }

    private suspend fun keepUpToDate() {
        // the app has better things to do when it starts
        delay(START_DELAY)
        while (true) {
            withTimeoutOrNull(prepareNewVersion()) {
                installWhenPossible()
                awaitCancellation()
            }
        }
    }

    /** @return the time to wait before the next check */
    private suspend fun prepareNewVersion(): Duration {
        try {
            _readyUpdate.value = findReadyUpdate()
            return CHECK_INTERVAL
        } catch (e: Exception) {
            // a download that the user pauses also ends with a CancellationException, and must not end everything
            currentCoroutineContext().ensureActive()
            // no network most of the time, the user has asked for nothing and must not be disturbed
            appLogger.w(throwable = e) { "The automatic update can't be prepared" }
            return RETRY_INTERVAL
        }
    }

    private suspend fun findReadyUpdate(): ReadyUpdate? {
        // a version that was withdrawn in the meantime is not installed
        val update = updateManager.findUpdate() ?: return null
        _readyUpdate.value?.takeIf { it.version == update.version }?.let { return it }
        if (history.attemptsFor(update.version.toString()) >= MAX_ATTEMPTS) {
            // it was installed, and the old version is still there: trying forever would restart the app each time
            if (!isProposed) updateManager.propose(update)
            isProposed = true
            return null
        }
        return updateManager.prepareUpdate(update)
    }

    private suspend fun installWhenPossible() {
        while (_readyUpdate.value != null) {
            waitForQuietMoment()
            install(AfterUpdate.StayInBackground) { !isQuitting && canRestartNow() }
        }
    }

    private suspend fun waitForQuietMoment() {
        var quietChecks = 0
        while (quietChecks < QUIET_CHECKS) {
            delay(QUIET_CHECK_INTERVAL)
            quietChecks = if (canRestartNow()) quietChecks + 1 else 0
        }
    }

    private suspend fun install(afterUpdate: AfterUpdate, canStopApp: () -> Boolean) = oneInstallation.withLock {
        _readyUpdate.value?.let { install(it, afterUpdate, canStopApp) }
    }

    private suspend fun install(update: ReadyUpdate, afterUpdate: AfterUpdate, canStopApp: () -> Boolean) {
        try {
            history.addAttemptFor(update.version.toString(), now())
            val result = update.install(afterUpdate, canStopApp)
            appLogger.i { "Automatic update to ${update.version}: $result" }
            if (result == InstallationResult.Postponed) {
                history.forgetLastAttempt()
                return
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            appLogger.e(throwable = e) { "The automatic update to ${update.version} can't be installed" }
        }
        // the next check starts again from the beginning
        _readyUpdate.value = null
    }

    companion object {
        val START_DELAY = 1.minutes
        val CHECK_INTERVAL = 6.hours
        val RETRY_INTERVAL = 30.minutes
        val QUIET_CHECK_INTERVAL = 20.seconds

        /** long enough to extract the files, but the user must not wait for the end of a download */
        val QUIT_TIMEOUT = 30.seconds

        /** the user may have closed a window only to open another one */
        const val QUIET_CHECKS = 3

        /** the first one can be interrupted, when the computer is shut down for example */
        const val MAX_ATTEMPTS = 2
    }
}
