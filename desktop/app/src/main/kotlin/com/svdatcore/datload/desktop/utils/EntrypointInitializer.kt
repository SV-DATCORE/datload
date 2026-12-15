package com.svdatcore.datload.desktop.utils

import co.touchlab.kermit.Severity
import com.svdatcore.datload.desktop.AppArguments
import com.svdatcore.datload.desktop.NativeExtractor
import com.svdatcore.datload.shared.util.schemakt.initializeForDatload
import dev.nucleusframework.core.runtime.NativeLibraryLoader.CACHE_DIR_PROPERTY
import io.github.amir1376.schemakt.Schema
import io.github.vinceglb.filekit.FileKit
import com.svdatcore.core.util.guardedEntry
import com.svdatcore.core.util.logger.AppLogger

enum class EntryType {
    GUI,
    CLI,
    NativeMessaging,
}

object EntrypointInitializer {
    private val booted = guardedEntry()
    fun boot(
        debug: Boolean = false,
        entryType: EntryType
    ) {
        booted.action {
            AppArguments.update {
                it.copy(
                    debug = debug,
                )
            }
            AppProperties.boot(AppInfo.definedPaths.appPropertiesFile)
            NativeExtractor.init(
                cacheDir = AppInfo.definedPaths.nativeCacheDir
            )
            System.setProperty(
                CACHE_DIR_PROPERTY,
                AppInfo.definedPaths.nativeCacheDir.resolve("nucleus").toString()
            )
            // FileKit is currently only used for file and directory pickers.
            // Its initialization has no effect, but we keep it here for future-proofing.
            FileKit.init(
                appId = AppInfo.packageName,
                filesDir = AppInfo.definedPaths.configDir.toFile(),
                cacheDir = AppInfo.definedPaths.systemDir.toFile(),
            )

            val isInDebugMode = AppInfo.isInDebugMode()
            val logFileName = when (entryType) {
                // the user can send it when something goes wrong
                EntryType.GUI -> "AppLog.log"
                EntryType.CLI -> "CliLog.log".takeIf { isInDebugMode }
                EntryType.NativeMessaging -> "NativeMessaging.log".takeIf { isInDebugMode }
            }
            AppLogger.init(
                writeToConsole = false,
                logFilePath = logFileName?.let { AppInfo.definedPaths.logDir / it },
                minSeverity = if (isInDebugMode) Severity.Verbose else Severity.Info,
            )
            Schema.initializeForDatload()
        }
    }
}
