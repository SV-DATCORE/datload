package com.svdatcore.datload.android.pages.add

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.svdatcore.core.util.torrent.TorrentLink
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The .torrent files that the other apps open with Datload. Only the activity that receives them may read them, and not
 * for long: they are copied. The copy is of no use once the download is added, it keeps what it needs.
 */
class ReceivedTorrentFiles(private val context: Context) {
    private val folder = File(context.cacheDir, "received-torrents")

    /**
     * @return the copy, null when [uri] is not a file of another app. A file that can't be read gives a missing copy: the
     * window then says that this torrent can't be used.
     */
    suspend fun receive(uri: Uri): File? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        return withContext(Dispatchers.IO) {
            deleteOldCopies()
            val copy = File(File(folder, UUID.randomUUID().toString()), fileName(uri))
            try {
                copy(uri, copy)
            } catch (e: IOException) {
                giveUp(copy, e)
            } catch (e: RuntimeException) {
                // the right to read it may be gone, and the errors of the other app come here as they are
                giveUp(copy, e)
            }
            copy
        }
    }

    private fun copy(uri: Uri, target: File) {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("The other app gives nothing")
        target.parentFile?.mkdirs()
        input.use { from ->
            target.outputStream().use { to ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var copied = 0L
                while (true) {
                    val count = from.read(buffer).takeIf { it >= 0 } ?: break
                    copied += count
                    if (copied > MAX_SIZE) throw IOException("This file is too large for a .torrent")
                    to.write(buffer, 0, count)
                }
            }
        }
    }

    private fun giveUp(copy: File, reason: Exception) {
        Log.w(TAG, "Can't read the received torrent", reason)
        copy.delete()
    }

    /**
     * the name comes from another app: it must not lead to another folder
     */
    private fun fileName(uri: Uri): String {
        val name = runCatching { displayName(uri) }.getOrNull().orEmpty()
            .substringAfterLast('/')
            .filterNot { it.isISOControl() }
            .removeSuffix(EXTENSION)
            .trim(' ', '.')
            .take(MAX_NAME_LENGTH)
        return name.ifEmpty { "torrent" } + EXTENSION
    }

    private fun displayName(uri: Uri): String? {
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME)
        return context.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun deleteOldCopies() {
        val limit = System.currentTimeMillis() - MAX_AGE.inWholeMilliseconds
        folder.listFiles()?.filter { it.lastModified() < limit }?.forEach { it.deleteRecursively() }
    }

    private companion object {
        const val TAG = "ReceivedTorrentFiles"
        const val EXTENSION = ".${TorrentLink.FILE_EXTENSION}"
        const val MAX_NAME_LENGTH = 60
        const val MAX_SIZE = 20L * 1024 * 1024
        val MAX_AGE = 1.days
    }
}
