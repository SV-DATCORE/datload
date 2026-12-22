package com.svdatcore.datload.updateapplier

import java.io.File
import java.util.concurrent.TimeUnit

class UpdateInstallerByWindowsExecutable(
    private val executable: File,
) : UpdateInstaller {
    override fun installUpdate(afterUpdate: AfterUpdate, canStopApp: () -> Boolean): Boolean {
        val installer = prepare(afterUpdate).start()
        // the user waits for it, or has already quit the app
        if (afterUpdate != AfterUpdate.StayInBackground) return true
        return installer.stopsAppOrIsStopped(canStopApp)
    }

    /**
     * The installer writes the new files next to the old ones, which takes a while, and only then stops the app: when
     * this function returns, the app has not been stopped.
     */
    internal fun Process.stopsAppOrIsStopped(canStopApp: () -> Boolean): Boolean {
        while (!waitFor(CHECK_INTERVAL_MS, TimeUnit.MILLISECONDS)) {
            if (!canStopApp()) {
                destroyForcibly().waitFor()
                return false
            }
        }
        check(exitValue() == 0) { "the installer has failed, exit code: ${exitValue()}" }
        return true
    }

    // without cmd: it cuts the path at characters like `&`, which the name of the user can contain
    internal fun prepare(afterUpdate: AfterUpdate) = ProcessBuilder(
        listOfNotNull(executable.absolutePath, "/S", afterUpdate.installerOption())
    )

    // see nsis-script-template.nsi
    private fun AfterUpdate.installerOption() = when (this) {
        AfterUpdate.OpenWindow -> null
        AfterUpdate.StayInBackground -> "/BACKGROUND"
        AfterUpdate.StayClosed -> "/STAYCLOSED"
    }

    private companion object {
        const val CHECK_INTERVAL_MS = 300L
    }
}