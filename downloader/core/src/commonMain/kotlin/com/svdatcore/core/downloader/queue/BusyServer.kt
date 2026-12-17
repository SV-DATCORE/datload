package com.svdatcore.core.downloader.queue

import com.svdatcore.core.downloader.DownloadManagerMinimalControl

// one or two refusals may come from wrong links, which must not keep the other files of their server waiting
private const val MAX_WAITING_FOR_SAME_SERVER = 3

/**
 * The files of a busy server must not all ask it again and again: some of them are enough to know when it has a place.
 * @param waitingItems the downloads which are asking a busy server
 */
internal fun DownloadManagerMinimalControl.isServerTooBusyFor(id: Long, waitingItems: Set<Long>): Boolean =
    waitingItems.size >= MAX_WAITING_FOR_SAME_SERVER &&
            waitingItems.count { haveSameServer(id, it) } >= MAX_WAITING_FOR_SAME_SERVER
