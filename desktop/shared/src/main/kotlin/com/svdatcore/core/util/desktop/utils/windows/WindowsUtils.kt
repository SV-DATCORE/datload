package com.svdatcore.core.util.desktop.utils.windows

import com.svdatcore.core.util.desktop.DesktopUtils
import com.svdatcore.core.util.desktop.poweraction.PowerAction
import com.svdatcore.core.util.desktop.poweraction.PowerActionWindows
import com.svdatcore.core.util.execAndWait

class WindowsUtils : DesktopUtils {
    private val powerActionWindows = PowerActionWindows()
    override fun openSystemProxySettings() {
        val result = execAndWait(
            arrayOf(
                "cmd", "/c", "start",
                "ms-settings:network-proxy",
            )
        )
        if (!result) {
            execAndWait(
                arrayOf(
                    "rundll32.exe shell32.dll,Control_RunDLL inetcpl.cpl,,4"
                )
            )
        }
    }

    override fun powerAction(): PowerAction {
        return powerActionWindows
    }
}
