package com.svdatcore.datload.android.util

import java.io.File

/**
 * Android refuses to pass a longer list to another app.
 */
private const val MAX_SHARED_FILES = 500

/**
 * A folder can't be shared, so a torrent that is one gives its files. Empty when there is nothing to share, or too much.
 */
fun shareableFilesOf(download: File): List<File> {
    return download.walkTopDown()
        .filter(File::isFile)
        .take(MAX_SHARED_FILES + 1)
        .toList()
        .takeIf { it.size <= MAX_SHARED_FILES }
        .orEmpty()
}
