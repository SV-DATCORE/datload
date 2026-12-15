package com.svdatcore.datload.desktop.youtube.ytdlp

/**
 * A video is often two downloads, the picture then the sound: this adds them into a single progress.
 */
data class TransferProgress(
    private val plannedBytes: Long? = null,
    private val files: Map<String, YtDlpOutput.Progress> = emptyMap(),
) {
    val downloadedBytes: Long get() = files.values.sumOf { it.downloadedBytes }

    val totalBytes: Long?
        get() {
            val expected = plannedBytes
                ?: files.values.map { it.totalBytes }.reduceOrNull { sum, size ->
                    if (sum == null || size == null) null else sum + size
                }
            return expected?.coerceAtLeast(downloadedBytes)
        }

    fun withPlan(plan: YtDlpOutput.Plan): TransferProgress = copy(plannedBytes = plan.totalBytes)

    fun withProgress(progress: YtDlpOutput.Progress): TransferProgress {
        return copy(files = files + (progress.fileName to progress))
    }
}
