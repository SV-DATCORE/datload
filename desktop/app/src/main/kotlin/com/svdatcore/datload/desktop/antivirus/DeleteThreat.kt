package com.svdatcore.datload.desktop.antivirus

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Deletes a dangerous download with its files, once the user has asked for it.
 *
 * @param files the ones of the download, null when they are not known: the folder of a torrent may also have files of
 * the user, which are never deleted
 * @param removeDownload does nothing when the user has already removed it from the list, maybe without its files
 * @return false when a file may still be there
 */
suspend fun deleteThreat(files: List<File>?, removeDownload: suspend () -> Unit): Boolean {
    removeDownload()
    return withContext(Dispatchers.IO) {
        files != null && files.map { !it.exists() || it.delete() }.all { it }
    }
}
