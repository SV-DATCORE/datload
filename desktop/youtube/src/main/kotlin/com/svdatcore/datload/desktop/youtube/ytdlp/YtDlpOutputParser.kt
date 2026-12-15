package com.svdatcore.datload.desktop.youtube.ytdlp

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

sealed interface YtDlpOutput {
    data class Plan(val totalBytes: Long?) : YtDlpOutput
    data class Progress(
        val fileName: String,
        val downloadedBytes: Long,
        val totalBytes: Long?,
        val isFinished: Boolean,
    ) : YtDlpOutput

    data class PostProcessing(val step: String) : YtDlpOutput
    data class FinalFile(val path: String) : YtDlpOutput
}

/**
 * yt-dlp is asked to print one JSON value per line behind a known prefix, the rest of its output is ignored
 */
object YtDlpOutputParser {
    private const val PLAN = "DATLOAD_PLAN "
    private const val PROGRESS = "DATLOAD_PROGRESS "
    private const val POST = "DATLOAD_POST "
    private const val FILE = "DATLOAD_FILE "

    val arguments = listOf(
        "--newline",
        "--progress",
        "--progress-delta", "0.5",
        "--progress-template",
        "download:$PROGRESS%(progress.{status,downloaded_bytes,total_bytes,total_bytes_estimate,filename})j",
        "--progress-template",
        "postprocess:$POST%(progress.{status,postprocessor})j",
        "--print",
        "before_dl:$PLAN%(.{requested_formats.:.filesize,requested_formats.:.filesize_approx,filesize,filesize_approx})j",
        "--print",
        "after_move:$FILE%(filepath)j",
    )

    fun parse(line: String): YtDlpOutput? {
        return when {
            line.startsWith(PROGRESS) -> line.jsonAfter(PROGRESS)?.let(::toProgress)
            line.startsWith(PLAN) -> line.jsonAfter(PLAN)?.let(::toPlan)
            line.startsWith(POST) -> line.jsonAfter(POST)?.let(::toPostProcessing)
            line.startsWith(FILE) -> line.jsonAfter(FILE)?.text()?.let(YtDlpOutput::FinalFile)
            else -> null
        }
    }

    private fun toProgress(json: JsonElement): YtDlpOutput.Progress? {
        val fields = json as? JsonObject ?: return null
        val fileName = fields["filename"].text() ?: return null
        val total = fields["total_bytes"].bytes() ?: fields["total_bytes_estimate"].bytes()
        val isFinished = fields["status"].text() == "finished"
        val downloaded = fields["downloaded_bytes"].bytes() ?: total.takeIf { isFinished } ?: 0
        return YtDlpOutput.Progress(fileName, downloaded, total, isFinished)
    }

    private fun toPlan(json: JsonElement): YtDlpOutput.Plan? {
        val fields = json as? JsonObject ?: return null
        val sizes = fields["requested_formats.:.filesize"] as? JsonArray
        val estimates = fields["requested_formats.:.filesize_approx"] as? JsonArray
        val total = if (sizes == null) {
            fields["filesize"].bytes() ?: fields["filesize_approx"].bytes()
        } else {
            sizes
                .mapIndexed { index, size -> size.bytes() ?: estimates?.getOrNull(index).bytes() }
                .reduceOrNull { sum, size -> if (sum == null || size == null) null else sum + size }
        }
        return YtDlpOutput.Plan(total)
    }

    private fun toPostProcessing(json: JsonElement): YtDlpOutput.PostProcessing? {
        val fields = json as? JsonObject ?: return null
        if (fields["status"].text() != "started") return null
        return fields["postprocessor"].text()?.let(YtDlpOutput::PostProcessing)
    }

    private fun String.jsonAfter(prefix: String): JsonElement? {
        return try {
            Json.parseToJsonElement(substring(prefix.length))
        } catch (_: SerializationException) {
            null // a line cut in half, the next one brings the same information
        }
    }

    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull
    private fun JsonElement?.bytes(): Long? = (this as? JsonPrimitive)?.doubleOrNull?.toLong()
}
