package com.svdatcore.datload.desktop.antivirus

import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import java.io.File

/**
 * @property arguments [FILE] is where the path of the file goes
 * @property threatCode what the program answers for a threat, null when any other answer than 0 can be one
 */
data class AntivirusCommand(val program: File, val arguments: List<String>, val threatCode: Int? = threatCodeOf(program)) {
    /** The path stays a single argument, whatever it contains: no shell reads it. */
    fun forFile(file: File): List<String> {
        val path = file.absolutePath
        val given = arguments.map { it.replace(FILE, path) }
        return listOf(program.path) + if (arguments.any { FILE in it }) given else given + path
    }

    companion object {
        const val FILE = "{file}"
        private val WORDS = Regex("\"([^\"]*)\"|(\\S+)")

        // Windows gives their arguments to a shell, which could execute a part of the name of a downloaded file
        private val SCRIPTS = setOf("bat", "cmd")

        /** ClamAV says 1 for a threat, 2 when it could not scan, for example without its list of viruses. */
        private fun threatCodeOf(program: File): Int? = if (program.name.startsWith("clam", ignoreCase = true)) 1 else null

        /** @return null when it can't be used */
        fun parse(text: String): AntivirusCommand? {
            val words = WORDS.findAll(text).map { it.groups[1]?.value ?: it.value }.toList()
            val program = words.firstOrNull()?.let(::File) ?: return null
            val isUsable = program.isAbsolute && program.isFile && program.extension.lowercase() !in SCRIPTS
            return AntivirusCommand(program, words.drop(1)).takeIf { isUsable }
        }

        /** The antivirus of this computer, null when none is known. */
        fun installed(): AntivirusCommand? = if (Platform.isWindows()) defender() else clamAv()

        private fun defender(): AntivirusCommand? {
            val program = File(System.getenv("ProgramFiles") ?: return null, "Windows Defender/MpCmdRun.exe")
            // without -DisableRemediation, the content of the archives is not scanned
            val arguments = listOf("-Scan", "-ScanType", "3", "-File", FILE, "-DisableRemediation")
            return AntivirusCommand(program, arguments).takeIf { program.isFile }
        }

        private fun clamAv(): AntivirusCommand? {
            val folders = System.getenv("PATH").orEmpty().split(File.pathSeparator) + "/usr/bin" + "/opt/homebrew/bin"
            return folders.map { File(it, "clamscan") }.firstOrNull { it.isAbsolute && it.canExecute() }
                ?.let { AntivirusCommand(it, listOf("--no-summary", "--recursive", FILE)) }
        }
    }
}
