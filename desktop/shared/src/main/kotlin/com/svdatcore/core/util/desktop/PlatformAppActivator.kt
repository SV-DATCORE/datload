package com.svdatcore.core.util.desktop

import com.svdatcore.core.util.desktop.activator.mac.MacAppActivator
import com.svdatcore.core.util.platform.Platform

interface PlatformAppActivator {
    fun active()

    companion object : PlatformAppActivator by getPlatformAppActivatorForCurrentOs()
}

class EmptyAppActivator : PlatformAppActivator {
    override fun active() {
        // no-op
    }
}

private fun getPlatformAppActivatorForCurrentOs() = when (Platform.getCurrentPlatform()) {
    Platform.Desktop.MacOS -> MacAppActivator()
    else -> EmptyAppActivator()
}