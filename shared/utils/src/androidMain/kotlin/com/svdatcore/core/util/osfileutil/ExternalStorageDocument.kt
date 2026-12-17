package com.svdatcore.core.util.osfileutil

import java.io.File

/**
 * How the files app of Android names the folders of the phone and of the memory cards.
 */
object ExternalStorageDocument {
    const val AUTHORITY = "com.android.externalstorage.documents"
    private const val PHONE = "primary"
    private val cardPath = Regex("/storage/([0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})(?:/(.*))?")

    /**
     * @param phone the folder that the user sees as the storage of the phone
     * @return null for a folder that this app can't show, like the private ones
     */
    fun idOf(folder: File, phone: File): String? {
        val path = folder.invariantSeparatorsPath
        val phonePath = phone.invariantSeparatorsPath
        if (path == phonePath || path.startsWith("$phonePath/")) {
            return "$PHONE:${path.removePrefix(phonePath).trim('/')}"
        }
        val (card, inside) = cardPath.matchEntire(path)?.destructured ?: return null
        return "$card:$inside"
    }
}
