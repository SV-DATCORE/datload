package com.svdatcore.datload.android.util

import android.app.Application
import com.svdatcore.datload.android.BuildConfig
import com.svdatcore.datload.shared.util.AppVersion
import com.svdatcore.datload.shared.util.SharedConstants
import com.svdatcore.core.util.platform.Platform
import okio.Path.Companion.toOkioPath

object AppInfo {
    val isInDebugMode: Boolean = BuildConfig.DEBUG
    lateinit var context: Application
    fun init(context: Application) {
        this.context = context
    }

    val platform = Platform.Android
    val version = AppVersion.get()

    val definedPaths by lazy {
        AndroidDefinedPaths(
            dataDir = context.filesDir.resolve(
                SharedConstants.dataDirName
            ).toOkioPath()
        )
    }
}
