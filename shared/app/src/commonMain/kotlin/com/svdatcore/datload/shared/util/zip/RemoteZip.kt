package com.svdatcore.datload.shared.util.zip

import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import com.svdatcore.core.downloader.connection.response.expectSuccess
import com.svdatcore.core.downloader.downloaditem.http.IHttpBasedDownloadCredentials
import com.svdatcore.datload.shared.util.useCancellable
import kotlinx.coroutines.withTimeout
import okio.buffer
import kotlin.time.Duration.Companion.seconds

enum class ZipFailure { NO_PARTIAL_DOWNLOAD, NOT_A_ZIP, TOO_MANY_FILES }

class ZipException(val failure: ZipFailure) : Exception("the content of the ZIP file can't be read: $failure")

/** Lists the files of a ZIP file which is still on its server: only its last bytes are received. */
class RemoteZip(private val client: HttpDownloaderClient) {
    /**
     * @throws ZipException when the server or the file does not allow it
     * @throws Exception when the server can't be reached or refuses
     */
    suspend fun list(credentials: IHttpBasedDownloadCredentials): List<ZipItem> = withTimeout(TIMEOUT) {
        val fileSize = readSize(credentials)
        val tailSize = minOf(fileSize, ZipDirectory.MAX_END_SIZE.toLong())
        val tail = read(credentials, fileSize - tailSize, tailSize)
        val place = ZipDirectory.find(tail, fileSize) ?: throw ZipException(ZipFailure.NOT_A_ZIP)
        if (place.size > MAX_DIRECTORY_SIZE) throw ZipException(ZipFailure.TOO_MANY_FILES)
        val startInTail = place.start - (fileSize - tailSize)
        val directory = when {
            place.size == 0L -> byteArrayOf()
            startInTail >= 0 -> tail.copyOfRange(startInTail.toInt(), (startInTail + place.size).toInt())
            else -> read(credentials, place.start, place.size)
        }
        ZipDirectory.read(directory) ?: throw ZipException(ZipFailure.NOT_A_ZIP)
    }

    private suspend fun readSize(credentials: IHttpBasedDownloadCredentials): Long {
        return client.connect(credentials, 0, 0).useCancellable { connection ->
            val response = connection.responseInfo.expectSuccess()
            response.contentRange?.fullSize?.takeIf { response.resumeSupport }
                ?: throw ZipException(ZipFailure.NO_PARTIAL_DOWNLOAD)
        }
    }

    private suspend fun read(credentials: IHttpBasedDownloadCredentials, start: Long, size: Long): ByteArray {
        return client.connect(credentials, start, start + size - 1).useCancellable { connection ->
            val response: HttpResponseInfo = connection.responseInfo.expectSuccess()
            // another part would be read as if it was this one
            if (!response.isPartial || response.contentRange?.range?.first != start) {
                throw ZipException(ZipFailure.NO_PARTIAL_DOWNLOAD)
            }
            connection.source.buffer().readByteArray(size)
        }
    }

    companion object {
        private val TIMEOUT = 60.seconds
        private const val MAX_DIRECTORY_SIZE = 32L * 1024 * 1024
        private val EXTENSIONS = setOf(
            "zip", "zipx", "jar", "war", "apk", "xapk", "apkm", "apks", "aab", "ipa", "xpi", "cbz", "epub", "nupkg",
        )

        /** many formats are ZIP files with another name */
        fun isZipName(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in EXTENSIONS
    }
}
