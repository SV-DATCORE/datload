package com.svdatcore.core.downloader.connection

import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import com.svdatcore.core.downloader.downloaditem.http.IHttpBasedDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.http.IHttpDownloadCredentials
import com.svdatcore.core.downloader.utils.ExceptionUtils
import com.svdatcore.core.downloader.utils.throwIf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

abstract class HttpDownloaderClient {
    /**
     * these headers will be placed at first and maybe overridden by another header
     */
    fun defaultHeadersInFirst() = linkedMapOf<String, String>(
        //empty for now!
    )

    /**
     * these headers will be added after others so they override existing headers
     */
    fun defaultHeadersInLast() = linkedMapOf(
        "accept-encoding" to "identity",
    )


    protected abstract suspend fun actualHead(
        credentials: IHttpDownloadCredentials,
        start: Long?,
        end: Long?,
    ): HttpResponseInfo

    protected abstract suspend fun actualConnect(
        credentials: IHttpBasedDownloadCredentials,
        start: Long?,
        end: Long?,
    ): Connection<HttpResponseInfo>

    suspend fun head(
        credentials: IHttpDownloadCredentials,
        start: Long?,
        end: Long?,
    ): HttpResponseInfo {
        return usingNetwork {
            actualHead(credentials, start, end)
        }
    }

    suspend fun connect(
        credentials: IHttpBasedDownloadCredentials,
        start: Long?,
        end: Long?,
    ): Connection<HttpResponseInfo> {
        return usingNetwork {
            actualConnect(credentials, start, end)
        }
    }

    suspend fun test(credentials: IHttpDownloadCredentials): HttpResponseInfo {
        val rangeTest = testRange(credentials)
        rangeTest.response?.let { return it }
        // server may return un-standard response we use headless (without resuming support)
        val wholeFile = head(credentials, null, null)
        if (rangeTest.mayWorkLater && wholeFile.isSuccessFul) {
            // without a second chance, a short failure would leave the whole download with a single connection
            testRange(credentials).response?.let { return it }
        }
        return wholeFile
    }

    /** @param response null when the server did not give a piece of the file correctly */
    private class RangeTest(val response: HttpResponseInfo?, val mayWorkLater: Boolean)

    private suspend fun testRange(credentials: IHttpDownloadCredentials): RangeTest {
        val response = try {
            head(credentials, 0, TESTED_LENGTH - 1)
        } catch (e: Exception) {
            e.throwIf { ExceptionUtils.isNormalCancellation(e) }
            // some servers may reset the connection (ECONNRESET) if we ask for bytes=0-255
            return RangeTest(response = null, mayWorkLater = true)
        }
        val isCorrect = response.isSuccessFul && response.totalLength != TESTED_LENGTH
        return RangeTest(
            response = response.takeIf { isCorrect },
            mayWorkLater = response.statusCode == TOO_MANY_REQUESTS || response.statusCode >= SERVER_ERROR,
        )
    }

    private suspend fun <T> usingNetwork(block: suspend () -> T): T {
        return withContext(Dispatchers.IO) {
            block()
        }
    }

    companion object {
        private const val TESTED_LENGTH = 256L
        private const val TOO_MANY_REQUESTS = 429
        private const val SERVER_ERROR = 500

        fun createRangeHeader(start: Long, end: Long?) = "Range" to "bytes=$start-${end ?: ""}"
        fun getDefaultUserAgent(): String = UserAgent.getDefault()
    }
}

