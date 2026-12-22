package com.svdatcore.datload.shared.util

import com.svdatcore.core.downloader.connection.Connection
import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Reads this connection in [block], then gives up what was not read.
 * A read does not listen to the coroutines, so the connection is aborted when the coroutine is cancelled.
 */
internal suspend fun <T> Connection<HttpResponseInfo>.useCancellable(
    block: (Connection<HttpResponseInfo>) -> T,
): T = coroutineScope {
    val aborter = launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            abort()
        }
    }
    try {
        withContext(Dispatchers.IO) {
            try {
                block(this@useCancellable)
            } finally {
                // without the abort, closing would first receive a part of what was not read
                abort()
                runCatching { close() }
            }
        }
    } finally {
        aborter.cancel()
    }
}
