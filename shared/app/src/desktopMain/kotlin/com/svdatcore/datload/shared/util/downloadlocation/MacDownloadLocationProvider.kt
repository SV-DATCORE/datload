package com.svdatcore.datload.shared.util.downloadlocation

import java.io.File

class MacDownloadLocationProvider : DesktopDownloadLocationProvider() {
    override fun getCurrentDownloadLocation(): File? {
        return getCommonDownloadLocation()
    }
}
