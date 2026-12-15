package com.svdatcore.datload.desktop.youtube.ytdlp

import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import java.io.File

/**
 * Turns what yt-dlp prints during a download into events. Immutable: [read] gives the next state.
 */
internal data class DownloadOutputReader(
    private val progress: TransferProgress = TransferProgress(),
    private val isConverting: Boolean = false,
    private val finalPath: String? = null,
    private val errors: List<String> = emptyList(),
    private val exitCode: Int? = null,
) {
    fun read(event: CommandEvent): Pair<DownloadOutputReader, YouTubeDownloadEvent?> {
        return when (event) {
            is CommandEvent.Exit -> copy(exitCode = event.code) to null
            is CommandEvent.Line -> when (val output = YtDlpOutputParser.parse(event.text)) {
                is YtDlpOutput.Plan -> transferring(progress.withPlan(output))
                is YtDlpOutput.Progress -> transferring(progress.withProgress(output))
                is YtDlpOutput.PostProcessing -> converting(output)
                is YtDlpOutput.FinalFile -> copy(finalPath = output.path) to null
                null -> remember(event) to null
            }
        }
    }

    /**
     * @throws YouTubeException when there is no usable file
     */
    fun result(workFolder: File): File {
        val code = exitCode ?: -1
        if (code != 0) throw YtDlpErrorClassifier.classify(errors, code)
        return finalPath?.let(::File)
            ?.takeIf { it.isFile && it.canonicalFile.startsWith(workFolder.canonicalFile) }
            ?: throw YouTubeException(YouTubeFailure.CONVERSION, "yt-dlp did not produce any file")
    }

    // the two outputs of the program are read in parallel: late progress lines must not hide the conversion
    private fun transferring(next: TransferProgress): Pair<DownloadOutputReader, YouTubeDownloadEvent?> {
        val news = YouTubeDownloadEvent.Transferring(next.downloadedBytes, next.totalBytes).takeIf { !isConverting }
        return copy(progress = next) to news
    }

    private fun converting(output: YtDlpOutput.PostProcessing): Pair<DownloadOutputReader, YouTubeDownloadEvent?> {
        if (isConverting || output.step == COVER_PREPARATION) return this to null
        return copy(isConverting = true) to YouTubeDownloadEvent.Converting
    }

    private fun remember(line: CommandEvent.Line): DownloadOutputReader {
        if (!line.isError) return this
        return copy(errors = (errors + line.text).takeLast(YtDlpEngine.MAX_ERROR_LINES))
    }

    private companion object {
        const val COVER_PREPARATION = "ThumbnailsConvertor" // runs before the download
    }
}
