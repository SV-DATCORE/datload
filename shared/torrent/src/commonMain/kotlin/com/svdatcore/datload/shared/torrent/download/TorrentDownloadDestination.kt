package com.svdatcore.datload.shared.torrent.download

import com.svdatcore.core.downloader.destination.DestWriter
import com.svdatcore.core.downloader.destination.DownloadDestination
import com.svdatcore.core.downloader.part.DownloadPart
import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadata
import java.io.File

/**
 * The engine writes directly where the user wants the files, as a torrent can be very large.
 *
 * @param isOutputOurs false until the download has started: a file or a folder that already has the same name belongs
 * to the user
 * @param metadata null while the content of the torrent is not known
 */
class TorrentDownloadDestination(
    outputFile: File,
    val workFolder: TorrentWorkFolder,
    val isOutputOurs: Boolean,
    private val metadata: TorrentMetadata?,
) : DownloadDestination(outputFile) {
    /**
     * The list of the files is kept, it is needed to delete them later.
     */
    override fun onAllPartsCompleted(onProgressUpdate: (Int?) -> Unit) {
        allPartsDownloaded = true
        workFolder.forgetProgress()
    }

    override fun cleanUpJunkFiles() = workFolder.delete()

    override fun getOutputFiles(): List<File> = TorrentOutput(outputFile, metadata).getFiles().orEmpty()

    override fun deleteOutputFile() {
        if (isOutputOurs) TorrentOutput(outputFile, metadata).delete()
    }

    override fun moveOutput(to: File) {
        if (isOutputOurs) TorrentOutput(outputFile, metadata).moveTo(to)
    }

    override fun canGetFileWriter(): Boolean = false
    override fun getWriterFor(part: DownloadPart): DestWriter = error("the torrent engine writes the files by itself")
    override suspend fun prepareFile(onProgressUpdate: (Int?) -> Unit) = Unit
    override suspend fun isDownloadedPartsIsValid(): Boolean = true
    override fun flush() = Unit
}
