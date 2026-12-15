package com.svdatcore.core.downloader.downloaditem.hls

import com.svdatcore.core.downloader.connection.Connection
import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import com.svdatcore.core.downloader.destination.DestWriter
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import com.svdatcore.core.downloader.part.MediaSegment
import com.svdatcore.core.downloader.part.PartDownloader
import com.svdatcore.core.util.HttpUrlUtils
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import com.svdatcore.core.downloader.utils.speedlimiter.SpeedLimiter
import kotlin.coroutines.cancellation.CancellationException

class HLSPartDownloader(
    part: MediaSegment,
    getDestWriter: () -> DestWriter,
    private val baseURL: String,
    private val client: HttpDownloaderClient,
    private val speedLimiters: List<SpeedLimiter>,
) : PartDownloader<
        MediaSegment
        >(
    part = part,
    getDestWriter = getDestWriter,
) {
    override fun howMuchCanRead(maxAllowed: Long): Long {
        return maxAllowed
    }

    override suspend fun connectAndVerify(): Connection<HttpResponseInfo> {
        val fullLink = part.link
            .takeIf { HttpUrlUtils.isValidUrl(it) }
            ?.let(HttpUrlUtils::createURL)
            ?: HttpUrlUtils.createURL(baseURL).resolve(part.link)
        requireNotNull(fullLink) {
            "link is incorrect! ${part.link}"
        }
        val connect = client.connect(
            HttpDownloadCredentials(fullLink.toString()),
            null, null,
        )
        if (stop || !currentCoroutineContext().isActive) {
            connect.close()
            throw CancellationException()
        }
        if (!connect.responseInfo.isSuccessFul) {
            connect.close()
            throw CancellationException()
        }
        part.length = connect.responseInfo.contentLength
        return connect.let {
            it.copy(
                source = speedLimiters.fold(it.source) { acc, thr ->
                    thr.source(acc)
                }
            )
        }

    }

    override fun onCanceled(e: Throwable) {
        if (!part.isCompleted) {
            // we should restart failed parts
            part.resetCurrent()
        }
        super.onCanceled(e)
    }

    override fun onFinish() {
        part.isCompleted = true
        super.onFinish()
    }
}
