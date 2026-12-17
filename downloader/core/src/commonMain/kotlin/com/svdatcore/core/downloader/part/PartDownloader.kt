package com.svdatcore.core.downloader.part

import com.svdatcore.core.downloader.anntation.HeavyCall
import com.svdatcore.core.downloader.connection.Connection
import com.svdatcore.core.downloader.destination.DestWriter
import com.svdatcore.core.downloader.exception.DownloadValidationException
import com.svdatcore.core.downloader.exception.PartTooManyErrorException
import com.svdatcore.core.downloader.exception.UnSuccessfulResponseException
import com.svdatcore.core.downloader.utils.ExceptionUtils
import com.svdatcore.core.downloader.utils.printStackIfNOtUsual
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.internal.closeQuietly
import java.io.EOFException
import java.net.SocketTimeoutException
import kotlin.concurrent.thread
import kotlin.math.min
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

const val PART_MAX_TRIES = 10
const val RetryDelay = 1_000L

// a cut connection is often available again at once
private const val FIRST_RETRY_DELAY = 250L

// the file of the previous connection must be released first
private const val RECONNECT_DELAY = 100L

// a connection never gives more at once
private const val READ_SIZE = 8 * 1024L

// after three seconds, TCP itself waits for a long time before it tries again
internal val MIN_SILENCE_LIMIT = 3.seconds

/** The answer of the server is complete, but it is only the beginning of what was asked. */
private class ShortAnswerException(receivedBytes: Long) : EOFException("the server sent less than expected") {
    /** false when asking again at once would mean one request for almost nothing */
    val isUseful = receivedBytes >= 64 * 1024
}

abstract class PartDownloader<
        TPart : DownloadPart
        >(
    val part: TPart,
    val getDestWriter: () -> DestWriter
) {
    private var thread: Thread? = null
    private var scope: CoroutineScope? = null
    private val _statusFlow = part.statusFlow
    val statusFlow = _statusFlow.asStateFlow()

    @Volatile
    internal var active = false

    /** true while it uses one of the allowed connections, a completed part is only about to become inactive */
    internal val isWorking: Boolean
        get() = active && !part.isCompleted

    internal val meter = TransferMeter()

    @Volatile
    private var connection: Connection<*>? = null

    /** the request which has no answer yet */
    @Volatile
    private var request: Job? = null

    @Volatile
    private var isReconnecting = false

    /** how long a connection may say nothing before it is replaced */
    @Volatile
    internal var silenceLimit = MIN_SILENCE_LIMIT

    private val retryRequests = Channel<Unit>(Channel.CONFLATED)

    @Volatile
    private var isWaitingToRetry = false

    /** the server has refused this part because it already has too many connections */
    internal val isRefusedByBusyServer: Boolean
        get() = isWaitingToRetry && isLastErrorARefusal

    /** it stays true during the next request, until another error */
    internal val isLastErrorARefusal: Boolean
        get() = lastException?.let(ExceptionUtils::isServerBusy) == true

    /**
     * @param pendingBytes the bytes which are received but not written yet, they are not counted in [DownloadPart.current]
     */
    abstract fun howMuchCanRead(maxAllowed: Long, pendingBytes: Long): Long

    /** false when the end of a connection must not be taken for the end of the part */
    protected open fun isEndOfPart(): Boolean = true

    @Volatile
    internal var tries = 0

    // make sure to not lake resource in this exception
    @Volatile
    private var lastCriticalException: Throwable? = null

    // make sure to not lake resource in this exception
    @Volatile
    private var lastException: Throwable? = null

    //just turn on (fast)
    fun start() {
        synchronized(this) {
            if (active) {
                return
            }
            stop = false
            active = true
        }
        val scope = CoroutineScope(SupervisorJob()).also {
            this.scope = it
        }
        scope.launch {
            tries = 0
            lastCriticalException = null
            lastException = null
            isReconnecting = false
            val result = runCatching {
                while (coroutineContext.isActive || !stop) {
                    if (tries > 0) {
                        waitBeforeRetry()
                    }
                    if (haveToManyErrors()) {
//                        println("tell them we have error!")
                        iCantRetryAnymore(
                            PartTooManyErrorException(
                                part,
                                lastException
                                    ?: Exception("BUG : if you see me please report it to the developer! when we encounter error so it have to be a least one last exception"),
                            )
                        )
                    }
                    if (part.isCompleted) {
                        println("WARNING $part is completed")
                    }
                    try {
                        download()
                    } catch (e: Exception) {
                        tries++
                        onCanceled(e)
                        when (canRetry(e)) {
                            CanRetryResult.Yes -> continue
                            CanRetryResult.No -> {}
                            CanRetryResult.NoAndStopDownloadJob -> iCantRetryAnymore(e)
                        }
                        break
                    }
                    //download progress started, but maybe we have errors
                    //wait for a finish/error event...
                    //await for cancel status to be emitted!
                    val status = withContext(NonCancellable) {
                        awaitFinishOrError()
                    }
                    when (status) {
                        is PartDownloadStatus.Canceled -> {
                            tries++
                            when (canRetry(status.e)) {
                                CanRetryResult.Yes -> continue
                                CanRetryResult.No -> {}
                                CanRetryResult.NoAndStopDownloadJob -> iCantRetryAnymore(status.e)
                            }
                            break
                        }

                        PartDownloadStatus.Completed -> break
                        else -> throw ShouldNotHappened("should not happened!")
                    }
                }
            }

            // it can be started again as soon as it is inactive, its new status must not be lost
            if (!part.isCompleted) {
                part.statusFlow.value = PartDownloadStatus.IDLE
            }
            active = false

            result.onFailure {
                if (it is ShouldNotHappened) {
                    throw it
                }
            }
        }
    }

    @Volatile
    var stop = false
    fun stop() {
        stop = true
        thread?.interrupt()
        // a thread which waits for the network does not see the interruption
        connection?.abort?.invoke()
        scope?.coroutineContext?.job?.cancel()
    }

    internal fun isSilentForTooLong(): Boolean {
        val silence = meter.silence() ?: return false
        return silence >= silenceLimit
    }

    /** Asks for the rest of the part with a new connection. */
    internal fun reconnect() {
        val silentConnection = connection
        val unansweredRequest = request
        if (silentConnection == null && unansweredRequest == null) return
        isReconnecting = true
        // if the next connection is slow to answer too, it is the habit of this server
        silenceLimit *= 2
        silentConnection?.abort() ?: unansweredRequest?.cancel()
    }

    /** Does not wait any longer before the next try, for example because the server has a free connection. */
    internal fun retryNow() {
        retryRequests.trySend(Unit)
    }

    private suspend fun waitBeforeRetry() {
        // an old request says nothing about the current state
        retryRequests.tryReceive()
        isWaitingToRetry = true
        try {
            val isRequested = withTimeoutOrNull(retryDelay()) { retryRequests.receive() } != null
            if (isRequested) {
                onWorkingAgain()
            }
        } finally {
            isWaitingToRetry = false
            isReconnecting = false
        }
    }

    private fun retryDelay(): Duration = when {
        isReconnecting -> RECONNECT_DELAY
        // the server works, it only gives the file in smaller pieces
        tries == 1 && (lastException as? ShortAnswerException)?.isUseful == true -> 0L
        tries == 1 && lastException !is UnSuccessfulResponseException -> FIRST_RETRY_DELAY
        else -> RetryDelay
    }.milliseconds

    private fun onWorkingAgain() {
        tries = 0
        lastCriticalException = null
    }

    suspend fun join() {
        withContext(Dispatchers.IO) {
            scope?.coroutineContext?.job?.join()
            thread?.join()
        }
    }


    private fun canRetry(e: Throwable): CanRetryResult {
        return when {
            ExceptionUtils.isNormalCancellation(e) -> {
                CanRetryResult.No
            }

            e is DownloadValidationException -> if (e.isCritical()) {
                //download validation occurs, and also it is critical,
                //so we can't proceed any further
                CanRetryResult.NoAndStopDownloadJob
            } else {
                CanRetryResult.Yes
            }

            else -> {
                CanRetryResult.Yes
            }
        }
    }

    lateinit var onTooManyErrors: ((Throwable) -> Unit)
    private fun iCantRetryAnymore(throwable: Throwable) {
        lastCriticalException = throwable
        GlobalScope.launch {
            onTooManyErrors(throwable)
        }
    }

    private fun haveToManyErrors(): Boolean {
        return tries >= PART_MAX_TRIES
    }

    private fun haveCriticalError(): Boolean {
        return lastCriticalException != null
    }

    internal fun injured(): Boolean {
        return haveToManyErrors() || haveCriticalError()
    }

    abstract suspend fun connectAndVerify(): Connection<*>

    private suspend fun download() {
        onNewStatus(PartDownloadStatus.Connecting)
        val conn = connect()
        thread = thread {
            val failure = runCatching { receive(conn) }.exceptionOrNull()
            thread = null
            connection = null
            // the file and the connection are released, the status can be announced
            when {
                failure == null -> onFinish()
                stop && !ExceptionUtils.isDestinationWriteFailure(failure) -> onCanceled(CancellationException())
                isReconnecting -> onCanceled(SocketTimeoutException("the connection was silent for too long"))
                else -> onCanceled(failure)
            }
        }
    }

    private suspend fun connect(): Connection<*> {
        meter.onRequestSent()
        try {
            return supervisorScope {
                val newRequest = async { connectAndVerify().also { connection = it } }
                request = newRequest
                newRequest.await()
            }
        } catch (e: Throwable) {
            meter.onClosed()
            // it may have been obtained at the moment of the cancellation
            connection?.closeQuietly()
            connection = null
            currentCoroutineContext().ensureActive()
            if (e is CancellationException && isReconnecting && !stop) {
                throw SocketTimeoutException("the server did not answer for too long")
            }
            throw e
        } finally {
            request = null
        }
    }

    private fun receive(conn: Connection<*>) {
        val downloadedBefore = part.howMuchProceed()
        try {
            getDestWriter().use { destWriter ->
                val blockWriter = BlockWriter(destWriter) { part.current += it }
                val isExhausted = try {
                    copyDataSync(conn, blockWriter)
                } finally {
                    // what is received is never asked again
                    blockWriter.write()
                }
                if (!isExhausted) {
                    // the rest belongs to another part: without this it would be received for nothing
                    conn.abort()
                }
            }
            if (!isEndOfPart()) {
                throw ShortAnswerException(part.howMuchProceed() - downloadedBefore)
            }
        } finally {
            meter.onClosed()
            conn.closeQuietly()
        }
    }

    protected open fun onCanceled(e: Throwable) {
        lastException = e
        val canceled = PartDownloadStatus.Canceled(e)
        onNewStatus(canceled)
        e.printStackIfNOtUsual()
//        if (!canceled.isNormalCancellation()) {
//            e.printStackTrace()
//        } else {
//            println("part cancelled because of ${e.localizedMessage ?: e::class.simpleName}")
//            e.printStackTrace()
//        }
    }

    protected open fun onFinish() {
        onNewStatus(PartDownloadStatus.Completed)
    }

    fun onNewStatus(partDownloadStatus: PartDownloadStatus) {
        _statusFlow.value = partDownloadStatus
    }

    /** @return true when the server has nothing more to send */
    @HeavyCall
    private fun copyDataSync(conn: Connection<*>, blockWriter: BlockWriter): Boolean {
        var totalReadCount = 0L
        while (true) {
            if (stop || Thread.currentThread().isInterrupted) {
                throw CancellationException()
            }
            val allowed = min(READ_SIZE, howMuchCanRead(READ_SIZE, blockWriter.pendingBytes))
            if (allowed <= 0) {
                return totalReadCount == conn.contentLength
            }
            val readCount = blockWriter.receive(conn.source, allowed)
            if (readCount == -1L) {
                return true
            }
            if (totalReadCount == 0L) {
                onWorkingAgain()
                onNewStatus(PartDownloadStatus.ReceivingData)
            }
            totalReadCount += readCount
            blockWriter.writeIfNeeded()
        }
    }

    suspend fun awaitFinishOrError(): PartDownloadStatus {
        return statusFlow.filter {
            when (it) {
                PartDownloadStatus.Completed,
                is PartDownloadStatus.Canceled,
                    -> true

                PartDownloadStatus.ReceivingData,
                PartDownloadStatus.Connecting,
                PartDownloadStatus.IDLE,
                    -> false
            }
        }.first()
    }

    suspend fun awaitToEnsureDataBeingTransferred(): Boolean {
        return withTimeoutOrNull(5.seconds) {
            val isThatOk = statusFlow.filter {
                when (it) {
                    PartDownloadStatus.Completed,
                    PartDownloadStatus.ReceivingData,
                        -> true

                    is PartDownloadStatus.Canceled,
                    PartDownloadStatus.Connecting,
                    PartDownloadStatus.IDLE,
                        -> false
                }
            }.first().let {
                when (it) {
                    is PartDownloadStatus.Canceled -> false
                    PartDownloadStatus.Completed -> true
                    PartDownloadStatus.ReceivingData -> true
                    PartDownloadStatus.Connecting,
                    PartDownloadStatus.IDLE,
                        -> error("should not happen")
                }
            }
            isThatOk
        } ?: false
    }

    suspend fun awaitIdle() {
        statusFlow.filter {
            when (it) {
                is PartDownloadStatus.Canceled,
                PartDownloadStatus.Completed,
                PartDownloadStatus.IDLE,
                    -> true

                PartDownloadStatus.Connecting,
                PartDownloadStatus.ReceivingData,
                    -> false
            }
        }.first()
    }

    class ShouldNotHappened(msg: String?) : RuntimeException(msg)
    private sealed interface CanRetryResult {
        data object Yes : CanRetryResult
        data object No : CanRetryResult
        data object NoAndStopDownloadJob : CanRetryResult
    }
}


