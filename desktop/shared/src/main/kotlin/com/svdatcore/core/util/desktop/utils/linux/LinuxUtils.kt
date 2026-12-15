package com.svdatcore.core.util.desktop.utils.linux

import com.svdatcore.core.util.desktop.DesktopUtils
import com.svdatcore.core.util.desktop.poweraction.PowerAction
import com.svdatcore.core.util.desktop.poweraction.PowerActionLinux
import com.svdatcore.core.util.execAndWait

class LinuxUtils : DesktopUtils {
    private val powerActionForLinux = PowerActionLinux()
    override fun openSystemProxySettings() {
        val desktopEnv = System.getenv("XDG_CURRENT_DESKTOP")
        when {
            desktopEnv?.contains("GNOME") ?: false -> {
                execAndWait(
                    arrayOf(
                        "gnome-control-center network"
                    )
                )
            }

            desktopEnv?.contains("KDE") ?: false -> {
                execAndWait(
                    arrayOf(
                        "systemsettings5 proxy"
                    )
                )
            }

            else -> {
                println("Can't open System Proxy Settings: Unsupported desktop environment: $desktopEnv")
            }
        }
    }

    override fun powerAction(): PowerAction {
        return powerActionForLinux
    }
}
