package com.svdatcore.core.util.desktop

import com.svdatcore.core.util.desktop.poweraction.PowerAction
import com.svdatcore.core.util.desktop.utils.linux.LinuxUtils
import com.svdatcore.core.util.desktop.utils.mac.MacOSUtils
import com.svdatcore.core.util.desktop.utils.windows.WindowsUtils
import com.svdatcore.core.util.platform.Platform


interface DesktopUtils {
    fun openSystemProxySettings()
    fun powerAction(): PowerAction

    companion object : DesktopUtils by getDesktopUtilOfCurrentOS()
}

private fun getDesktopUtilOfCurrentOS(): DesktopUtils {
    val platform = Platform.getCurrentPlatform() as Platform.Desktop
    return when (platform) {
        Platform.Desktop.Windows -> WindowsUtils()
        Platform.Desktop.MacOS -> MacOSUtils()
        Platform.Desktop.Linux -> LinuxUtils()
    }
}

