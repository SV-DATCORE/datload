package com.svdatcore.datload.automatic

import com.svdatcore.core.util.platform.Arch
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.datload.UpdateManager
import com.svdatcore.datload.updateapplier.AfterUpdate
import com.svdatcore.datload.updateapplier.InstallationResult
import com.svdatcore.datload.updateapplier.ReadyUpdate
import com.svdatcore.datload.updateapplier.UpdateApplier
import com.svdatcore.datload.updatechecker.UpdateChecker
import com.svdatcore.datload.updatechecker.UpdateInfo
import com.svdatcore.datload.updatechecker.UpdateSource
import io.github.z4kn4fein.semver.Version
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.time.Duration

/** The releases that are published, and what happens on this computer. */
internal class FakeUpdates {
    var published: String? = null
    var networkFailure: Exception? = null
    var installationFailure: Exception? = null
    var preparationFailure: Exception? = null

    /** the time that the files take to be extracted */
    var installationTime = Duration.ZERO
    var isSupported = true
    var checks = 0
    val prepared = mutableListOf<String>()
    val installed = mutableListOf<Pair<String, AfterUpdate>>()

    private val source = UpdateSource.DirectDownloadLink("https://example.com/app", "app", null, null)
    private val checker = object : UpdateChecker(currentVersion = Version.parse("1.2.0")) {
        override suspend fun getMyPlatformLatestVersion(): UpdateInfo? {
            checks++
            networkFailure?.let { throw it }
            return published?.let {
                UpdateInfo(Version.parse(it), Platform.Desktop.Windows, Arch.X64, listOf(source), "")
            }
        }
    }

    private val applier = object : UpdateApplier {
        override fun updateSupported() = isSupported
        override suspend fun prepareUpdate(updateInfo: UpdateInfo): ReadyUpdate {
            preparationFailure?.let { throw it }
            prepared += updateInfo.version.toString()
            return object : ReadyUpdate {
                override val version = updateInfo.version
                override suspend fun install(
                    afterUpdate: AfterUpdate,
                    canStopApp: () -> Boolean,
                ): InstallationResult = withContext(NonCancellable) {
                    installationFailure?.let { throw it }
                    val steps = 10
                    repeat(steps) {
                        delay(installationTime / steps)
                        if (!canStopApp()) return@withContext InstallationResult.Postponed
                    }
                    installed += version.toString() to afterUpdate
                    InstallationResult.Started
                }
            }
        }

        override suspend fun applyUpdate(updateInfo: UpdateInfo) = error("only the user can ask for it")
        override suspend fun cleanup() = Unit
    }

    val manager = UpdateManager(checker, applier)
}

internal class MemoryUpdateHistory : UpdateHistory {
    private var attempt: UpdateAttempt? = null
    override fun last() = attempt
    override fun save(attempt: UpdateAttempt) {
        this.attempt = attempt
    }
}
