package com.svdatcore.datload.desktop.utils

import com.svdatcore.datload.desktop.AppArguments
import com.svdatcore.datload.desktop.storage.DesktopDefinedPaths
import com.svdatcore.datload.shared.util.AppVersion
import com.svdatcore.datload.shared.util.SharedConstants
import com.svdatcore.core.util.logger.appLogger
import com.svdatcore.core.util.platform.Platform
import okio.Path.Companion.toOkioPath
import java.io.File
import java.io.IOException

object FileNameConstants {
    const val mainApp = "Datload"
    const val cliApp = "DatloadCli"
    const val nativeMessagingHost = "DatloadNativeMessagingHost"
}

object AppInfo {
    val name = SharedConstants.appName
    val displayName = SharedConstants.appDisplayName
    val packageName = SharedConstants.packageName
    val website = SharedConstants.projectWebsite
    val sourceCode = SharedConstants.projectSourceCode
    val translationsUrl = SharedConstants.projectTranslations


    val version = AppVersion.get()
    val platform = Platform.getCurrentPlatform()

    val currentExecutable: String? = run {
        System.getProperty("jpackage.app-path")
    }

    fun calcExecutable(nameWithoutExtension: String): String? {
        return currentExecutable?.let {
            val file = File(it)
            val extension = file.extension
            val targetFileName = buildString(file.name.length) {
                append(nameWithoutExtension)
                if (extension.isNotEmpty()) {
                    append(".")
                    append(extension)
                }
            }
            file.parentFile.resolve(targetFileName).path
        }
    }

    val mainExeFile: String? = run {
        calcExecutable(FileNameConstants.mainApp)
    }
    val cliExeFile: String? = run {
        calcExecutable(FileNameConstants.cliApp)
    }
    val nativeMessagingExeFile: String? = run {
        calcExecutable(FileNameConstants.nativeMessagingHost)
    }

    private fun File.findAppFolder() = generateSequence(this) { it.parentFile }
        .firstOrNull { it.name.endsWith(".app") }

    val installationFolder: String? = run {
        mainExeFile?.let(::File)
            ?.parentFile // executable path
            ?.let {
                when (Platform.getCurrentPlatform()) {
                    Platform.Desktop.Linux -> it.parentFile // <installationFolder>/bin/Datload
                    Platform.Desktop.MacOS -> it.findAppFolder() // /Applications/Datload.app
                    Platform.Desktop.Windows -> it // <installationFolder>/Datload.exe
                    else -> null
                }?.path
            }
    }

    internal fun getUserDataDir(): File {
        val dataDirName = SharedConstants.dataDirName
        return File(System.getProperty("user.home"), dataDirName)
    }

    val dataDir by lazy {
        PortableUtil.getPortableDataDir(installationFolder) ?: getUserDataDir()
    }
    val definedPaths = DesktopDefinedPaths(dataDir.toOkioPath())
}

fun AppInfo.isAppInstalled(): Boolean {
    return AppInfo.currentExecutable != null
}

/** A portable folder is left alone: the user chose it, and can share it between accounts. */
fun AppInfo.closeDataDirToOtherAccounts() {
    if (dataDir != getUserDataDir()) return
    try {
        dataDir.toPath().closeToOtherAccounts()
    } catch (e: IOException) {
        appLogger.e(e) { "can't close $dataDir to the other accounts" }
    }
}

fun AppInfo.isInIDE(): Boolean {
    return !isAppInstalled()
}

fun AppInfo.isInDebugMode(): Boolean {
    return AppArguments.get().debug || AppProperties.isDebugMode() || isInIDE()
}
