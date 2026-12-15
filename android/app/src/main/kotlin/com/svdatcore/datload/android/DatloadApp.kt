package com.svdatcore.datload.android

import android.app.Application
import co.touchlab.kermit.Severity
import com.svdatcore.datload.android.di.Di
import com.svdatcore.datload.android.util.DatloadAppManager
import com.svdatcore.datload.android.util.AndroidGlobalExceptionHandler
import com.svdatcore.datload.android.util.AppInfo
import com.svdatcore.datload.shared.ApplicationBackgroundTracker
import com.svdatcore.datload.shared.repository.BaseAppRepository
import com.svdatcore.datload.shared.util.appinfo.PreviousVersion
import com.svdatcore.datload.shared.util.schemakt.initializeForDatload
import io.github.amir1376.schemakt.Schema
import com.svdatcore.core.util.logger.AppLogger
import kotlinx.coroutines.CoroutineScope
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class DatloadApp : Application(), KoinComponent {
    val appManager: DatloadAppManager by inject()
    val appRepository: BaseAppRepository by inject()
    val previousVersion: PreviousVersion by inject()
    val scope: CoroutineScope by inject()
    override fun onCreate() {
        super.onCreate()
        AppInfo.init(this)
        AppLogger.init(
            writeToConsole = true,
            logFilePath = null,
            minSeverity = Severity.Verbose,
        )
        Di.boot(this)
        Schema.initializeForDatload()
        ApplicationBackgroundTracker.boot(this)
        appRepository.boot()
        previousVersion.boot()
        Thread.setDefaultUncaughtExceptionHandler(
            AndroidGlobalExceptionHandler(
                this,
                Thread.getDefaultUncaughtExceptionHandler(),
            )
        )
        appManager.boot()
    }
}
