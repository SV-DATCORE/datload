package com.svdatcore.datload.desktop.utils

import com.svdatcore.datload.desktop.NativeExtractor
import com.svdatcore.core.util.desktop.mac.native.MacOSNativeFilesInResources
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.asDesktop
import com.svdatcore.core.util.platform.isMac
import com.svdatcore.core.util.platform.isWindows
import com.svdatcore.core.util.withoutJPackageEnvVariable
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.text.iterator

/**
 * Launch executables and detach them from the current process
 */
object DetachedLauncher {

    fun launch(
        executable: File,
        vararg args: String
    ) {
        val absExecutable = executable.absoluteFile
        try {
            when (Platform.asDesktop()) {
                Platform.Desktop.Windows -> execViaWmi(absExecutable, args.toList())
                Platform.Desktop.Linux,
                Platform.Desktop.MacOS -> execViaSetsid(absExecutable, args.toList())
            }
        } catch (e: IOException) {
            throw IllegalStateException(
                "Failed to detach-launch '${absExecutable.path}' with args ${args.toList()}",
                e
            )
        }
    }

    // Windows: native messaging hosts run inside the browser's Job Object.
    // A normal child process (even ProcessBuilder) inherits that Job and
    // dies when the browser/port disconnects. WMI's Win32_Process.Create
    // spawns via the WMI provider host (WmiPrvSE.exe), which is NOT part
    // of the browser's Job, so the child survives independently.
    private fun execViaWmi(exePath: File, args: List<String>) {
        val process = wmiProcess(exePath, args).start()
        val finished = process.waitFor(10, TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
            throw IOException("powershell did not respond within timeout while launching '${exePath.path}'")
        }
        val exitCode = process.exitValue()
        if (exitCode != 0) {
            throw IOException("Win32_Process.Create failed for '${exePath.path}' with WMI return code $exitCode")
        }
    }

    // The command and the folder are environment variables: PowerShell also ends
    // a quoted text at a typographic apostrophe, which a folder can have in its name.
    internal fun wmiProcess(exePath: File, args: List<String>): ProcessBuilder {
        val fullCommand = buildString {
            append(exePath.path.winQuoteArg())
            for (a in args) {
                append(' ')
                append(a.winQuoteArg())
            }
        }

        val currentDir = exePath.parentFile?.path
        val currentDirArg = if (currentDir != null) $$"; CurrentDirectory = $env:DATLOAD_LAUNCH_FOLDER" else ""

        val wmiScript = $$"""
            $p = Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{ CommandLine = $env:DATLOAD_LAUNCH_COMMAND$$currentDirArg }
            if ($p.ReturnValue -ne 0) { exit $p.ReturnValue }
        """.trimIndent()

        return ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command", wmiScript)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            // this is not necessary here but new versions of jpackage might need this to be added
            .withoutJPackageEnvVariable()
            .apply {
                environment()["DATLOAD_LAUNCH_COMMAND"] = fullCommand
                if (currentDir != null) environment()["DATLOAD_LAUNCH_FOLDER"] = currentDir
            }
    }

    private fun String.winQuoteArg(): String {
        if (isNotEmpty() && none { it == ' ' || it == '\t' || it == '"' }) return this
        val sb = StringBuilder("\"")
        var backslashes = 0
        for (c in this) {
            when (c) {
                '\\' -> {
                    backslashes++; sb.append(c)
                }

                '"' -> {
                    sb.append("\\".repeat(backslashes + 1)); sb.append(c); backslashes = 0
                }

                else -> {
                    backslashes = 0; sb.append(c)
                }
            }
        }
        sb.append("\\".repeat(backslashes)).append("\"")
        return sb.toString()
    }

    private val macSetSidPath by lazy {
        NativeExtractor
            .getFromResource(MacOSNativeFilesInResources.setsid)
            .absolutePath
    }

    private fun getSetsidExecutablePath(): String {
        return if (Platform.isMac()) macSetSidPath
        else "setsid"
    }

    // Linux/macOS: browsers sandbox native hosts with a process group /
    // session too. setsid detaches into a brand-new session so the child
    // isn't in the browser's session and survives it exiting/killing.
    // No shell involved -> no quoting needed, argv passed directly.
    private fun execViaSetsid(exePath: File, args: List<String>) {
        val command = buildList {
            add(getSetsidExecutablePath())
            add(exePath.path)
            addAll(args)
        }
        ProcessBuilder(command)
            .directory(exePath.parentFile)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .redirectInput(redirectToNull())
            .withoutJPackageEnvVariable()
            .start()
    }

    private fun redirectToNull(): ProcessBuilder.Redirect? {
        val nullPath = if (Platform.isWindows()) "NUL" else "/dev/null"
        return ProcessBuilder.Redirect.from(File(nullPath))
    }
}
