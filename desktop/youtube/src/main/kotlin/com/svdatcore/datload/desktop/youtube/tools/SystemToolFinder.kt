package com.svdatcore.datload.desktop.youtube.tools

import java.io.File

interface InstalledProgramFinder {
    fun findYtDlp(): File?
    fun findFfmpeg(): File?
    fun findJsRuntime(): JsRuntime?
}

/**
 * Looks for the programs the user already has.
 */
class SystemToolFinder(
    searchPath: String = System.getenv("PATH").orEmpty(),
    private val executableSuffix: String,
    private val readVersion: (File) -> String? = ::readProgramVersion,
) : InstalledProgramFinder {
    // a relative entry would run whatever sits in the current folder
    private val folders = searchPath.split(File.pathSeparatorChar)
        .map { it.trim().removeSurrounding("\"") }
        .filter { it.isNotEmpty() }
        .map(::File)
        .filter { it.isAbsolute }

    override fun findYtDlp(): File? = find("yt-dlp")

    override fun findFfmpeg(): File? {
        return find("ffmpeg") { it.resolveSibling("ffprobe$executableSuffix").isFile }
    }

    override fun findJsRuntime(): JsRuntime? {
        return findRuntime(JsRuntime.Kind.DENO, minimum = listOf(2, 3))
            ?: findRuntime(JsRuntime.Kind.NODE, minimum = listOf(22, 0))
    }

    private fun findRuntime(kind: JsRuntime.Kind, minimum: List<Int>): JsRuntime? {
        val program = find(kind.ytDlpName) ?: return null
        val version = versionNumber.find(readVersion(program).orEmpty())?.destructured ?: return null
        val (major, minor) = version.toList().map { it.toInt() }
        val isRecent = major > minimum[0] || (major == minimum[0] && minor >= minimum[1])
        return if (isRecent) JsRuntime(kind, program) else null
    }

    private fun find(name: String, isUsable: (File) -> Boolean = { true }): File? {
        return folders
            .map { it.resolve("$name$executableSuffix") }
            .firstOrNull { it.isFile && it.canExecute() && isUsable(it) }
    }

    private companion object {
        val versionNumber = Regex("""(\d{1,4})\.(\d{1,4})""")
    }
}
