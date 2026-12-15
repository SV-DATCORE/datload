package com.svdatcore.core.util.desktop.utils.mac

import com.svdatcore.core.util.desktop.DesktopUtils
import com.svdatcore.core.util.desktop.poweraction.PowerAction
import com.svdatcore.core.util.desktop.poweraction.PowerActionMac
import com.svdatcore.core.util.execAndWait

class MacOSUtils : DesktopUtils {
    private val powerActionForMac = PowerActionMac()
    override fun openSystemProxySettings() {
        val commands = listOf(
            arrayOf("open", "x-apple.systempreferences:com.apple.Network-Settings.extension"),
            arrayOf("open", "/System/Library/PreferencePanes/Network.prefPane"),
            arrayOf("open", "/System/Preferences/Network")
        )

        for (command in commands) {
            if (execAndWait(command)) return
        }
    }

    override fun powerAction(): PowerAction {
        return powerActionForMac
    }
}
