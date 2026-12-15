package com.svdatcore.datload

import java.io.File

fun interface UpdateDownloadLocationProvider {
    fun getSaveLocation(): File
}