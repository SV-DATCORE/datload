package com.svdatcore.datload.desktop.youtube.ytdlp

import com.svdatcore.datload.desktop.youtube.format.AudioCodec
import com.svdatcore.datload.desktop.youtube.format.VideoContainer
import com.svdatcore.datload.desktop.youtube.format.YouTubeFormat
import com.svdatcore.datload.desktop.youtube.link.YouTubeLink
import com.svdatcore.datload.desktop.youtube.tools.YouTubeTools
import java.io.File

/**
 * Builds the command lines. They are passed as lists, never through a shell.
 */
object YtDlpArguments {
    /**
     * every file yt-dlp creates for a download starts with this
     */
    const val MEDIA_NAME = "media"
    private const val SOCKET_TIMEOUT_SECONDS = "20"
    private const val PARALLEL_FRAGMENTS = "4"

    fun metadata(tools: YouTubeTools, link: YouTubeLink): List<String> {
        return common(tools) + listOf("--dump-json", "--skip-download", "--", link.canonicalUrl)
    }

    fun download(
        tools: YouTubeTools,
        format: YouTubeFormat,
        infoFile: File,
        workFolder: File,
        speedLimit: Long,
    ): List<String> {
        return common(tools) +
                YtDlpOutputParser.arguments +
                listOf("--concurrent-fragments", PARALLEL_FRAGMENTS) +
                (if (speedLimit > 0) listOf("--limit-rate", speedLimit.toString()) else emptyList()) +
                formatArguments(format) +
                listOf(
                    "-P", workFolder.absolutePath,
                    "-o", "$MEDIA_NAME.%(ext)s",
                    "--load-info-json", infoFile.absolutePath,
                )
    }

    private fun common(tools: YouTubeTools) = listOf(
        tools.ytDlp.absolutePath,
        "--ignore-config",
        "--no-plugin-dirs",
        "--no-playlist",
        "--no-update",
        "--color", "never",
        "--encoding", "utf-8",
        "--socket-timeout", SOCKET_TIMEOUT_SECONDS,
        "--ffmpeg-location", tools.ffmpeg.absolutePath,
        "--js-runtimes", tools.jsRuntime.run { "${kind.ytDlpName}:${executable.absolutePath}" },
    )

    private fun formatArguments(format: YouTubeFormat) = when (format) {
        is YouTubeFormat.Video -> videoArguments(format)
        is YouTubeFormat.Audio -> audioArguments(format)
    }

    private fun videoArguments(format: YouTubeFormat.Video): List<String> {
        val container = format.container
        val resolution = format.maxResolution?.let { "res:$it" } ?: "res"
        val sorting = listOf(resolution, "fps") + codecPreference(container)
        val change = if (container.needsConversion || container == VideoContainer.WEBM) {
            "--recode-video" // does nothing when the file is already in this container
        } else {
            "--remux-video"
        }
        return listOf(
            "-f", videoSelector(container),
            "-S", sorting.joinToString(","),
            "--merge-output-format", mergeContainer(container),
            change, container.extension,
            "--embed-metadata",
        ) + mergeSpeedup(container)
    }

    /**
     * yt-dlp puts the index of an MP4 at its beginning after each step, which writes the whole video again each time.
     * The title is added after the merge: doing it once, at that moment, is enough.
     */
    private fun mergeSpeedup(container: VideoContainer): List<String> = when (mergeContainer(container)) {
        "mp4" -> listOf("--postprocessor-args", "Merger+ffmpeg_o:-movflags 0")
        else -> emptyList()
    }

    private fun videoSelector(container: VideoContainer): String = when (container) {
        VideoContainer.MP4 -> "bv*[ext=mp4][protocol=https]+ba[ext=m4a]/bv*+ba/b"
        VideoContainer.WEBM -> "bv*[ext=webm]+ba[ext=webm]/bv*+ba/b"
        VideoContainer.MKV -> "bv*+ba/b"
        VideoContainer.MOV, VideoContainer.AVI, VideoContainer.FLV -> {
            val codec = requireNotNull(container.videoCodecPrefix) { "$container accepts only one video codec" }
            "bv*[vcodec^=$codec]+ba[ext=m4a]/b[vcodec^=$codec]"
        }
    }

    private fun codecPreference(container: VideoContainer): List<String> = when (container) {
        VideoContainer.MKV -> emptyList()
        VideoContainer.WEBM -> listOf("vcodec:vp9", "acodec:opus")
        else -> listOf("vcodec:h264", "acodec:aac")
    }

    private fun mergeContainer(container: VideoContainer): String = when (container) {
        VideoContainer.MKV -> "mkv"
        VideoContainer.WEBM -> "webm/mkv"
        else -> "mp4"
    }

    private fun audioArguments(format: YouTubeFormat.Audio): List<String> {
        val codec = format.codec
        return listOf(
            "-f", codec.sourceCodecPrefix?.let { "ba[acodec^=$it]/ba/b" } ?: "ba/b",
            "--extract-audio",
            "--audio-format", if (codec == AudioCodec.AAC) AudioCodec.M4A.ytDlpName else codec.ytDlpName,
            "--audio-quality", format.bitrateKbps?.let { "${it}K" } ?: "0",
        ) + conversionFixes(codec) + tagArguments(codec)
    }

    private fun conversionFixes(codec: AudioCodec): List<String> = when (codec) {
        // for yt-dlp "aac" is an .m4a file, the raw stream is copied out of it
        AudioCodec.AAC -> listOf("--remux-video", codec.extension)
        // yt-dlp drops its own "-acodec alac", ffmpeg would then make a lossy AAC
        AudioCodec.ALAC -> listOf("--postprocessor-args", "ExtractAudio+ffmpeg_o:-acodec alac")
        AudioCodec.MP3, AudioCodec.M4A, AudioCodec.OPUS, AudioCodec.FLAC, AudioCodec.WAV, AudioCodec.VORBIS -> emptyList()
    }

    private fun tagArguments(codec: AudioCodec): List<String> {
        // a raw AAC stream has no room for a title either
        val metadata = if (codec == AudioCodec.AAC) emptyList() else listOf("--embed-metadata")
        val cover = if (codec.canHoldCover) listOf("--embed-thumbnail", "--convert-thumbnails", "jpg") else emptyList()
        return metadata + cover
    }
}
