package com.svdatcore.core.downloader.queue

import com.svdatcore.core.downloader.DownloadManagerEvents
import com.svdatcore.core.downloader.DownloadManagerMinimalControl
import com.svdatcore.core.downloader.downloaditem.DownloadItemContext
import com.svdatcore.core.downloader.downloaditem.EmptyContext
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import java.util.Collections
import kotlin.time.Duration

/** The downloads end when the test asks for it. */
internal class FakeDownloadControl(
    /** the last bytes must be written before a download is really stopped */
    private val stopDuration: Duration = Duration.ZERO,
    private val serverOf: (id: Long) -> String = { "localhost" },
) : DownloadManagerMinimalControl {
    val started: MutableList<Long> = Collections.synchronizedList(mutableListOf())
    val stopped: MutableList<Long> = Collections.synchronizedList(mutableListOf())
    private val completed = Collections.synchronizedSet(mutableSetOf<Long>())
    private val active = Collections.synchronizedSet(mutableSetOf<Long>())
    override val listOfJobsEvents = MutableSharedFlow<DownloadManagerEvents>()

    override suspend fun startJob(id: Long, context: DownloadItemContext) {
        active += id
        started += id
        listOfJobsEvents.emit(DownloadManagerEvents.OnJobStarting(item(id), context))
    }

    override suspend fun stopJob(id: Long, context: DownloadItemContext) {
        stopped += id
        // like the real one: it could already start again while its last bytes are being written
        active -= id
        delay(stopDuration)
        announceStop(id)
    }

    override fun canActivateJob(id: Long) = id !in completed && id !in active

    override fun haveSameServer(id: Long, otherId: Long) = serverOf(id) == serverOf(otherId)

    /** The server is too busy for this download. */
    suspend fun refuse(id: Long) {
        listOfJobsEvents.emit(DownloadManagerEvents.OnJobWaiting(item(id), EmptyContext))
    }

    suspend fun accept(id: Long) {
        listOfJobsEvents.emit(DownloadManagerEvents.OnJobStarted(item(id), EmptyContext))
    }

    suspend fun complete(id: Long) {
        completed += id
        listOfJobsEvents.emit(DownloadManagerEvents.OnJobCompleted(item(id), EmptyContext))
    }

    suspend fun cancel(id: Long) {
        active -= id
        announceStop(id)
    }

    private suspend fun announceStop(id: Long) {
        listOfJobsEvents.emit(DownloadManagerEvents.OnJobCanceled(item(id), EmptyContext, CancellationException()))
    }

    suspend fun awaitListener() {
        while (listOfJobsEvents.subscriptionCount.value == 0) delay(5)
    }

    private fun item(id: Long) =
        HttpDownloadItem(link = "http://${serverOf(id)}/$id", id = id, folder = "", name = "$id")
}
