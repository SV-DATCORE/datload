package com.svdatcore.core.downloader.destination

import com.svdatcore.core.downloader.part.DownloadPart
import com.svdatcore.core.downloader.utils.calcPercent
import okhttp3.internal.closeQuietly
import java.io.File
import java.io.FileNotFoundException
import java.nio.Buffer
import java.nio.ByteBuffer

class SegmentedDownloadDestination(
    // a directory unique for this item!
    val tempDirectory: File,
    val getFileName: (DownloadPart) -> String,
    val getAllParts: () -> List<DownloadPart>,
    val appendMode: Boolean,
    outputFile: File,
    /** last changes to the joined file */
    private val finishFile: (File) -> Unit = {},
    /** waits until a file is really on the disk */
    private val saveFile: (File) -> Unit = File::syncToDisk,
) : DownloadDestination(outputFile) {
    // the completed segments which may still be in the memory of the system only
    private val unsavedFiles = mutableSetOf<File>()

    private fun getFileOfPart(downloadPart: DownloadPart): File {
        val id = downloadPart.getID()
        return tempDirectory.resolve("$id")
    }

    override fun getWriterFor(part: DownloadPart): DestWriter {
        tempDirectory.mkdirs()
        val tFile = getFileOfPart(part)
        val writer = DatloadFileHandle(SharedFileHandle(tFile))
        val newSize = if (appendMode) {
            writer.size()
        } else {
            // part starts from the beginning
            0
        }
        writer.resize(newSize)
        val destWriter = DestWriter(
            id = part.getID(),
            file = tFile,
            seekPos = newSize,
            writer = writer,
        )
        synchronized(this) {
            fileParts.add(destWriter)
        }
        return destWriter
    }

    override fun onPartCancelled(part: DownloadPart) {
        val id = part.getID()
        synchronized(this) {
            // the super class forgets the writers, so they must be closed first
            fileParts
                .filter { it.id == id }
                .forEach { it.writer.closeQuietly() }
            if (part.isCompleted) {
                unsavedFiles.add(getFileOfPart(part))
            }
            super.onPartCancelled(part)
        }
    }

    private fun closeAllWriters() {
        synchronized(this) {
            fileParts.forEach { it.writer.closeQuietly() }
            fileParts.clear()
            unsavedFiles.clear()
        }
    }

    override fun canGetFileWriter(): Boolean {
        return true
    }

    override suspend fun prepareFile(onProgressUpdate: (Int?) -> Unit) {

    }

    override suspend fun isDownloadedPartsIsValid(): Boolean {
        return tempDirectory.exists()
    }

    fun isDownloadPartValid(part: DownloadPart): Boolean {
        return getFileOfPart(part).exists()
    }

    override fun cleanUpJunkFiles() {
        // Windows doesn't delete a file which is still open
        closeAllWriters()
        repeat(DELETE_MAX_TRIES) { failedTries ->
            if (failedTries > 0) {
                Thread.sleep(DELETE_RETRY_DELAY)
            }
            // when a file can't be deleted, the other ones are deleted anyway
            if (tempDirectory.deleteRecursively()) {
                return
            }
        }
        println("WARNING: some segments can't be deleted from $tempDirectory")
    }

    override fun onAllPartsCompleted(onProgressUpdate: (Int?) -> Unit) {
        assemble(
            getAllParts()
                .sortedBy { it.getID() }
                .map { tempDirectory.resolve(getFileName(it)) },
            outputFile,
            onProgressUpdate
        )
        finishFile(outputFile)
        super.onAllPartsCompleted(onProgressUpdate)
    }

    fun assemble(
        sources: List<File>,
        destination: File,
        onProgress: (Int) -> Unit
    ) {
        // opening the destination empties it, and it may already be complete
        sources.firstOrNull { !it.exists() }?.let { throw FileNotFoundException("segment not found: $it") }
        DownloadDestination.prepareDestinationFolder(outputFile)
        val totalLength = sources.sumOf { it.length() }
        var totalWritten = 0L
        // a stream would reserve this memory again for each read, which is slow when there are thousands of small segments
        val buffer = ByteBuffer.allocateDirect(COPY_BUFFER_SIZE)
        var percent = 0
        destination.outputStream().channel.use { dst ->
            sources.forEach { sourceFile ->
                sourceFile.inputStream().channel.use { src ->
                    onProgress(percent)
                    while (true) {
                        buffer.startFilling()
                        val len = src.read(buffer)
                        if (len == -1) break
                        buffer.startEmptying()
                        while (buffer.hasRemaining()) dst.write(buffer)
                        totalWritten += len

                        val newPercent = calcPercent(totalWritten, totalLength)
                        if (newPercent != percent) {
                            onProgress(newPercent)
                            percent = newPercent
                        }
                    }
                }
            }
        }
        onProgress(100)
    }

    /**
     * Only the completed segments are kept after an interruption, the other ones start again from their beginning.
     * The disk can take seconds: nobody waits for it, the segments start and end in the meantime.
     */
    override fun flush() {
        val files = synchronized(this) {
            val openPartIds = fileParts.map { it.id }.toSet()
            // a segment can be completed before [onPartCancelled] is called for it
            val closingFiles = getAllParts()
                .filter { it.getID() in openPartIds && it.isCompleted }
                .map(::getFileOfPart)
            (unsavedFiles + closingFiles).also { unsavedFiles.clear() }
        }
        // the segments may be deleted in the meantime, at the end of the download
        try {
            files.forEach(saveFile)
        } catch (e: Exception) {
            // the next flush must not say that they are saved
            synchronized(this) { unsavedFiles.addAll(files) }
            throw e
        }
    }

    private companion object {
        // another program (an antivirus for example) may lock a file for a short time
        const val DELETE_MAX_TRIES = 5
        const val DELETE_RETRY_DELAY = 100L
        const val COPY_BUFFER_SIZE = 1024 * 1024
    }
}

// [ByteBuffer] only has its own versions of these functions since Android 14, the ones of [Buffer] are everywhere
private fun Buffer.startFilling() {
    clear()
}

private fun Buffer.startEmptying() {
    flip()
}
