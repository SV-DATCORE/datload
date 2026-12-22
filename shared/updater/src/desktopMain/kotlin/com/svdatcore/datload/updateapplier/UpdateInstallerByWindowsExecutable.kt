package com.svdatcore.datload.updateapplier

import java.io.File

class UpdateInstallerByWindowsExecutable(
    private val executable: File,
) : UpdateInstaller {
    override fun installUpdate() {
        prepare().start()
    }

    // without cmd: it cuts the path at characters like `&`, which the name of the user can contain
    internal fun prepare() = ProcessBuilder(executable.absolutePath, "/S")
}