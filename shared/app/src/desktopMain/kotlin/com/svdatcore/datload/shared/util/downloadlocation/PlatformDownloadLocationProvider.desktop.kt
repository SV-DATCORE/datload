package com.svdatcore.datload.shared.util.downloadlocation

import com.svdatcore.datload.shared.util.SystemDownloadLocationProvider
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.asDesktop

actual fun getPlatformDownloadLocationProvider(): SystemDownloadLocationProvider {
    return when (Platform.asDesktop()) {
        Platform.Desktop.Windows -> WindowsDownloadLocationProvider()
        Platform.Desktop.Linux -> LinuxDownloadLocationProvider()
        Platform.Desktop.MacOS -> MacDownloadLocationProvider()
    }
}
