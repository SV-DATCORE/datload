package com.svdatcore.datload.desktop.youtube.download

import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.desktop.youtube.link.YouTubeLink
import com.svdatcore.datload.desktop.youtube.metadata.YouTubeVideoInfo
import com.svdatcore.datload.desktop.youtube.ytdlp.YouTubeDownloadEvent
import com.svdatcore.datload.desktop.youtube.ytdlp.YouTubeEngine
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

data class EngineCall(val link: YouTubeLink, val format: YouTubeFormat, val workFolder: File, val speedLimit: Long)

class FakeEngine(
    private val info: suspend (YouTubeLink) -> YouTubeVideoInfo = { error("not expected") },
    var onDownload: suspend FlowCollector<YouTubeDownloadEvent>.(EngineCall) -> Unit = { succeed(it) },
) : YouTubeEngine {
    val calls = CopyOnWriteArrayList<EngineCall>()
    val forgotten = CopyOnWriteArrayList<YouTubeLink>()
    val stopped = CopyOnWriteArrayList<EngineCall>()

    override suspend fun fetchInfo(link: YouTubeLink) = info(link)
    override suspend fun forget(link: YouTubeLink) {
        forgotten += link
    }

    override fun download(
        link: YouTubeLink,
        format: YouTubeFormat,
        workFolder: File,
        speedLimit: Long,
    ): Flow<YouTubeDownloadEvent> = flow {
        val call = EngineCall(link, format, workFolder, speedLimit)
        calls += call
        workFolder.mkdirs()
        try {
            onDownload(call)
        } finally {
            stopped += call
        }
    }

    companion object {
        suspend fun FlowCollector<YouTubeDownloadEvent>.succeed(call: EngineCall) {
            emit(YouTubeDownloadEvent.Transferring(0, 5))
            val media = call.workFolder.resolve("media.${call.format.fileExtension}")
            media.writeText("media")
            emit(YouTubeDownloadEvent.Transferring(5, 5))
            emit(YouTubeDownloadEvent.Converting)
            emit(YouTubeDownloadEvent.Finished(media))
        }

        suspend fun FlowCollector<YouTubeDownloadEvent>.hang(call: EngineCall, bytes: Int = 3) {
            call.workFolder.resolve("media.f137.mp4.part").writeText("x".repeat(bytes))
            emit(YouTubeDownloadEvent.Transferring(bytes.toLong(), 100))
            awaitCancellation()
        }
    }
}
