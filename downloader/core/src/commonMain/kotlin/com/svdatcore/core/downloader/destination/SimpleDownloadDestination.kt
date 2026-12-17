package com.svdatcore.core.downloader.destination

import com.svdatcore.core.downloader.anntation.HeavyCall
import com.svdatcore.core.downloader.part.DownloadPart
import com.svdatcore.core.downloader.utils.EmptyFileCreator
import com.svdatcore.core.util.tryAtomicMove
import java.io.File
import java.io.IOException

class SimpleDownloadDestination(
    file: File,
    val appendExtensionToIncompleteDownloads: Boolean,
    val downloadId: Long,
    private val emptyFileCreator: EmptyFileCreator,
) : DownloadDestination(
    outputFile = file,
) {
    // this is only used when appendExtensionToIncompleteDownloads is true
    val incompleteFile by lazy {
        IncompleteFileUtil.addIncompleteIndicator(outputFile, downloadId)
    }

    private val fileToWrite: File = if (appendExtensionToIncompleteDownloads) {
        incompleteFile
    } else {
        outputFile
    }

    private var _fileHandle: DatloadFileHandle? = null
    private val fileHandle: DatloadFileHandle
        get() {
            synchronized(this) {
                if (_fileHandle == null) {
                    return initFileHandle()
                }
            }
            return _fileHandle!!
        }

    private fun initFileHandle(): DatloadFileHandle {
        // let's open a file for writing to it!
        // it will be removed when all parts are cancelled so this method
        // maybe called multiple times
        val handle = DatloadFileHandle(SharedFileHandle(fileToWrite))
        _fileHandle = handle
        return handle
    }

    private fun removeFileHandle() {
        //close and release handle to unlock the file
        synchronized(this) {
            _fileHandle?.close()
            _fileHandle = null
        }
    }

    override fun onAllFilePartsRemoved() {
        super.onAllFilePartsRemoved()
//        println("release handle")
        removeFileHandle()
    }

    override fun onAllPartsCompleted(onProgressUpdate: (Int?) -> Unit) {
        if (appendExtensionToIncompleteDownloads) {
            // this function maybe called at some point that we may not even start download yet.
            // for example when the download has already completed, the DownloadJob will call this function! so we should do nothing.
            val incompleteFile = incompleteFile
            if (!incompleteFile.exists()) {
                return
            }
            val completeFile = outputFile
            // delete old file if exists to override with new one!
            if (completeFile.exists()) {
                completeFile.delete()
            }
            try {
                renameIncompleteFile()
            } catch (e: Exception) {
                // prevent remove the part file if it can't be moved by us!
                throw IllegalStateException(
                    "failed to move .part file to the actual output file! ${e.localizedMessage}",
                    e
                )
            }
        }
        // clean up junk files called in the super class
        super.onAllPartsCompleted(onProgressUpdate)
    }

    /** Windows does not rename an open file: the last connection or an antivirus may still hold it for an instant. */
    private fun renameIncompleteFile() {
        repeat(RENAME_MAX_TRIES - 1) {
            try {
                return incompleteFile.tryAtomicMove(outputFile)
            } catch (_: IOException) {
                Thread.sleep(RENAME_RETRY_DELAY)
            }
        }
        incompleteFile.tryAtomicMove(outputFile)
    }

    var outputSize: Long = -1
    override fun getWriterFor(
        part: DownloadPart,
    ): DestWriter {
        if (!canGetFileWriter()) {
            throw IllegalStateException("First check then ask for...")
        }
        // the file is closed when its last writer leaves, it must not happen between these lines
        synchronized(this) {
            returnIfAlreadyHaveWriter(part.getID())?.let { return it }
            return DestWriter(
                part.getID(),
                fileToWrite,
                part.current,
                fileHandle,
            ).also(fileParts::add)
        }
    }

    override fun flush() {
        val handle = synchronized(this) { _fileHandle }
        if (handle != null) {
            handle.flushOrThrowIfRuined()
        } else {
            // the last connection has just closed the file, which is not a proof that it is on the disk
            val file = if (fileToWrite.exists()) fileToWrite else outputFile
            file.syncToDisk()
        }
    }

    fun prepareDestinationFolder() {
        DownloadDestination.prepareDestinationFolder(fileToWrite)
    }

    @HeavyCall
    override suspend fun prepareFile(onProgressUpdate: (Int?) -> Unit) {
//        println("preparing file ")
//        println("file info path=$outputFile size=${outputFile.runCatching { length() }.getOrNull()}")
        val incompleteFile = fileToWrite
        prepareDestinationFolder()
        emptyFileCreator
            .prepareFile(incompleteFile, outputSize, onProgressUpdate)
    }

    /**
     * restart download if file was deleted by user!
     * this function will be called when the download is resumed, and it's not completed yet.
     */
    override suspend fun isDownloadedPartsIsValid(): Boolean {
        val targetFile = fileToWrite
        val fileExists = targetFile.exists()
        val fileEqualToContentSize = targetFile.length() == outputSize
        return fileExists && fileEqualToContentSize
    }

    override fun canGetFileWriter(): Boolean {
        return true
    }

    override fun updateLastModified() {
        runCatching {
            requestedToChangeLastModified?.let {
                fileToWrite.setLastModified(it)
            }
        }
    }

    override fun moveOutput(to: File) {
        if (appendExtensionToIncompleteDownloads) {
            val incompleteFile = incompleteFile
            if (incompleteFile.exists()) {
                try {
                    incompleteFile.tryAtomicMove(IncompleteFileUtil.addIncompleteIndicator(to, downloadId))
                } catch (e: Exception) {
                    throw IllegalStateException(
                        "Failed to move .part file to the new destination: ${e.localizedMessage}",
                        e,
                    )
                }
            }
        }
        super.moveOutput(to)
    }

    override fun cleanUpJunkFiles() {
        // remove incomplete file if exists
        val incompleteFile = incompleteFile
        if (incompleteFile.exists()) {
            incompleteFile.delete()
        }
    }

    private companion object {
        const val RENAME_MAX_TRIES = 20
        const val RENAME_RETRY_DELAY = 100L
    }
}
