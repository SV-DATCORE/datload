package com.svdatcore.core.downloader

import com.svdatcore.core.downloader.downloaditem.DownloadItemContext
import com.svdatcore.core.downloader.downloaditem.EmptyContext

/** Downloads start and stop in their own coroutines: a context lost here would make a queue forget its download. */
internal class ContextProvider {
    private val contexts = mutableMapOf<Long, DownloadItemContext>()

    @Synchronized
    fun getContext(id: Long): DownloadItemContext {
        return contexts.getOrDefault(id, EmptyContext)
    }

    @Synchronized
    fun setContext(id: Long, context: DownloadItemContext) {
        if (context == EmptyContext) {
            removeContext(id)
            return
        }
        contexts[id] = context
    }

    @Synchronized
    fun removeContext(id: Long) {
        contexts.remove(id)
    }

    @Synchronized
    fun updateContext(id: Long, block: (DownloadItemContext) -> DownloadItemContext) {
        setContext(id, getContext(id).let(block))
    }
}
