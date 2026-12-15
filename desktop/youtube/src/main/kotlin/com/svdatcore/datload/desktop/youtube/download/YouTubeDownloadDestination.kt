package com.svdatcore.datload.desktop.youtube.download

import com.svdatcore.core.downloader.destination.DestWriter
import com.svdatcore.core.downloader.destination.DownloadDestination
import com.svdatcore.core.downloader.exception.DestinationWriteException
import com.svdatcore.core.downloader.part.DownloadPart
import java.io.File
import java.io.IOException

/**
 * yt-dlp writes in [workFolder], the user only sees the finished file.
 */
class YouTubeDownloadDestination(
    outputFile: File,
    val workFolder: File,
    private val delivery: FileDelivery,
    isOutputOurs: Boolean,
) : DownloadDestination(outputFile) {
    /**
     * false until this download has made its file: one that already has the same name belongs to the user
     */
    @Volatile
    var isOutputOurs = isOutputOurs
        private set

    /**
     * bytes already received, the pictures and the description are not part of the download
     */
    fun receivedBytes(): Long {
        return workFolder.listFiles().orEmpty()
            .filter { it.isFile && it.name.startsWith(MEDIA_PREFIX) && it.extension !in sideExtensions }
            .sumOf { it.length() }
    }

    suspend fun deliver(media: File) {
        try {
            prepareDestinationFolder(outputFile)
            delivery.deliver(media, outputFile, canReplace = isOutputOurs)
        } catch (e: IOException) {
            throw DestinationWriteException(e)
        }
        isOutputOurs = true
    }

    override fun cleanUpJunkFiles() {
        workFolder.deleteRecursively()
    }

    override fun deleteOutputFile() {
        if (isOutputOurs) super.deleteOutputFile()
    }

    override fun canGetFileWriter(): Boolean = false
    override fun getWriterFor(part: DownloadPart): DestWriter = error("yt-dlp writes the files by itself")
    override suspend fun prepareFile(onProgressUpdate: (Int?) -> Unit) = Unit
    override suspend fun isDownloadedPartsIsValid(): Boolean = true
    override fun flush() = Unit

    private companion object {
        const val MEDIA_PREFIX = "media."
        val sideExtensions = setOf("webp", "jpg", "jpeg", "png", "ytdl", "json")
    }
}
