package com.svdatcore.datload.desktop.youtube.tools

import com.svdatcore.core.util.platform.Arch
import com.svdatcore.core.util.platform.Platform

enum class YouTubeTool(val label: String) {
    YT_DLP("yt-dlp"),
    FFMPEG("FFmpeg"),
    JS_RUNTIME("Deno"),
}

/**
 * @property archiveFolder folder to take from the zip, null when the asset is the program itself
 * @property approximateBytes only used to tell the user what to expect
 */
data class ToolPackage(
    val tool: YouTubeTool,
    val repository: String,
    val assetName: String,
    val executableName: String,
    val archiveFolder: String?,
    val approximateBytes: Long,
)

/**
 * The official release files for this computer.
 */
class ToolCatalog(
    private val platform: Platform.Desktop,
    private val arch: Arch,
) {
    private val executableSuffix = if (platform == Platform.Desktop.Windows) ".exe" else ""

    fun packageOf(tool: YouTubeTool): ToolPackage? = when (tool) {
        YouTubeTool.YT_DLP -> ytDlp()
        YouTubeTool.FFMPEG -> ffmpeg()
        YouTubeTool.JS_RUNTIME -> deno()
    }

    private fun ytDlp(): ToolPackage? {
        val (asset, bytes) = when (platform) {
            Platform.Desktop.Windows -> when (arch) {
                Arch.X64 -> "yt-dlp.exe" to 24_000_000L
                Arch.Arm64 -> "yt-dlp_arm64.exe" to 23_000_000L
                Arch.X32 -> "yt-dlp_x86.exe" to 19_000_000L
                Arch.Arm32 -> return null
            }

            Platform.Desktop.Linux -> when (arch) {
                Arch.X64 -> "yt-dlp_linux" to 41_000_000L
                Arch.Arm64 -> "yt-dlp_linux_aarch64" to 41_000_000L
                else -> return null
            }

            Platform.Desktop.MacOS -> "yt-dlp_macos" to 38_000_000L
        }
        return ToolPackage(
            tool = YouTubeTool.YT_DLP,
            repository = "yt-dlp/yt-dlp",
            assetName = asset,
            executableName = "yt-dlp$executableSuffix",
            archiveFolder = null,
            approximateBytes = bytes,
        )
    }

    private fun ffmpeg(): ToolPackage? {
        if (platform != Platform.Desktop.Windows) return null
        val (target, bytes) = when (arch) {
            Arch.X64 -> "win64" to 93_000_000L
            Arch.Arm64 -> "winarm64" to 66_000_000L
            Arch.X32 -> "win32" to 77_000_000L
            Arch.Arm32 -> return null
        }
        return ToolPackage(
            tool = YouTubeTool.FFMPEG,
            repository = "yt-dlp/FFmpeg-Builds",
            assetName = "ffmpeg-master-latest-$target-gpl-shared.zip",
            executableName = "ffmpeg$executableSuffix",
            archiveFolder = "bin",
            approximateBytes = bytes,
        )
    }

    private fun deno(): ToolPackage? {
        val cpu = when (arch) {
            Arch.X64 -> "x86_64"
            Arch.Arm64 -> "aarch64"
            else -> return null
        }
        val system = when (platform) {
            Platform.Desktop.Windows -> "pc-windows-msvc"
            Platform.Desktop.Linux -> "unknown-linux-gnu"
            Platform.Desktop.MacOS -> "apple-darwin"
        }
        return ToolPackage(
            tool = YouTubeTool.JS_RUNTIME,
            repository = "denoland/deno",
            assetName = "deno-$cpu-$system.zip",
            executableName = "deno$executableSuffix",
            archiveFolder = "",
            approximateBytes = 44_000_000L,
        )
    }
}
