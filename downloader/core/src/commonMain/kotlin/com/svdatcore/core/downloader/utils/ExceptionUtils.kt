package com.svdatcore.core.downloader.utils

import com.svdatcore.core.downloader.exception.DestinationWriteException
import com.svdatcore.core.downloader.exception.DownloadIsInUnstableStateException
import com.svdatcore.core.downloader.exception.PartTooManyErrorException
import com.svdatcore.core.downloader.exception.UnSuccessfulResponseException
import kotlinx.coroutines.CancellationException
import java.io.InterruptedIOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

object ExceptionUtils {
    fun isNormalCancellation(e: Throwable): Boolean {
        return e is CancellationException
    }

    fun isIOInterrupted(e: Throwable): Boolean {
        return e is InterruptedIOException
    }

    fun isNetworkError(e: Throwable): Boolean {
        return e is UnknownHostException ||
                e is SocketException ||
                e is SocketTimeoutException
    }

    fun isResponseError(e: Throwable): Boolean {
        return e is UnSuccessfulResponseException
    }

    fun isServerBusy(e: Throwable): Boolean {
        return refusalOf(e)?.isServerBusy == true
    }

    fun isLinkRefused(e: Throwable): Boolean {
        return refusalOf(e)?.isLinkRefused == true
    }

    private fun refusalOf(e: Throwable): UnSuccessfulResponseException? {
        val actualError = if (e is PartTooManyErrorException) e.cause else e
        return actualError as? UnSuccessfulResponseException
    }

    fun isDestinationWriteFailure(e: Throwable): Boolean {
        return e is DestinationWriteException
    }
    fun isDownloadInUnstableState(e: Throwable): Boolean {
        return e is DownloadIsInUnstableStateException
    }

    fun isDownloadRestoreStateRequired(throwable: Throwable): Boolean {
        return isDestinationWriteFailure(throwable) || isDownloadInUnstableState(throwable)
    }
}

inline fun <T : Throwable> T.throwIf(condition: (T) -> Boolean) {
    if (condition(this)) {
        throw this
    }
}

inline fun <T : Throwable> T.throwIfCancelled() {
    throwIf { ExceptionUtils.isNormalCancellation(this) }
}

fun <T> Result<T>.throwIfCancelled() = onFailure { it.throwIfCancelled() }


fun Throwable.printStackIfNOtUsual() {
    if (
        ExceptionUtils.isNormalCancellation(this) ||
        ExceptionUtils.isNetworkError(this) ||
        ExceptionUtils.isIOInterrupted(this) ||
        ExceptionUtils.isResponseError(this)
    ) {
        return
    }
    printStackTrace()
}
