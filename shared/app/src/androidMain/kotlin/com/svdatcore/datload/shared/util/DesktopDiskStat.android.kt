package com.svdatcore.datload.shared.util

import com.svdatcore.core.downloader.utils.IDiskStat
import java.io.File

actual typealias PlatformDiskStat = AndroidDiskStat

class AndroidDiskStat : IDiskStat {
    override fun getRemainingSpace(path: File): Long {
        return path.freeSpace
    }
}
