package com.svdatcore.datload.shared.torrent.metadata

/**
 * The names in a torrent are chosen by a stranger: they must never lead out of the download folder, and they must be
 * accepted by the disk, whatever the system.
 */
object TorrentPaths {
    private const val FALLBACK = "torrent"
    private const val MAX_NAME_LENGTH = 150
    private const val MAX_EXTENSION_LENGTH = 16
    private val separators = Regex("""[/\\]""")

    // the last ones are invisible and can make "gpj.exe" look like "exe.jpg"
    private val forbidden = Regex("""[\\/:*?"<>|\p{Cntrl}\u200e\u200f\u202a-\u202e\u2066-\u2069]""")
    private val forbiddenBeforeDot = Regex("${forbidden.pattern}+(?=\\.)")
    private val spaces = Regex("""\s+""")

    // Windows opens a device instead of a file, even when one of these names is followed by a dot and anything else
    private val reservedOnWindows = Regex("""(?i)^(con|prn|aux|nul|com[0-9¹²³]|lpt[0-9¹²³]|conin\$|conout\$) *(?=\.|$)""")

    fun safeName(name: String): String {
        val cleaned = name.replace(forbiddenBeforeDot, "").replace(forbidden, " ").replace(spaces, " ").trim(' ').trimEnd(' ', '.')
        if (cleaned.all { it == '.' || it == ' ' }) return FALLBACK
        return limitLength(cleaned).replace(reservedOnWindows) { "${it.groupValues[1]}_" }
    }

    /**
     * @return names separated by `/`, inside the folder of the torrent
     */
    fun safePath(path: String): String {
        return path.split(separators)
            .filter { it.isNotBlank() && it.trim() != "." && it.trim() != ".." }
            .map(::safeName)
            .ifEmpty { listOf(FALLBACK) }
            .joinToString("/")
    }

    /**
     * Cleaning two names may give the same one, and for Windows and macOS `a.txt` is also `A.TXT`.
     *
     * A torrent may have been made to have thousands of them: the search continues from the last number.
     */
    fun distinct(paths: List<String>): List<String> {
        val taken = HashSet<String>(paths.size)
        val lastNumbers = HashMap<String, Int>()
        return paths.map { path ->
            val key = path.lowercase()
            if (taken.add(key)) return@map path
            var number = lastNumbers[key] ?: 0
            do number++ while (!taken.add(numbered(path, number).lowercase()))
            lastNumbers[key] = number
            numbered(path, number)
        }
    }

    private fun numbered(path: String, number: Int): String {
        val folder = path.substringBeforeLast('/', "")
        val (base, extension) = splitExtension(path.substringAfterLast('/'))
        return (if (folder.isEmpty()) "" else "$folder/") + "${base}_$number$extension"
    }

    private fun limitLength(name: String): String {
        if (name.length <= MAX_NAME_LENGTH) return name
        val (base, extension) = splitExtension(name)
        val length = MAX_NAME_LENGTH - extension.length
        val end = if (base[length - 1].isHighSurrogate()) length - 1 else length
        return base.take(end).trimEnd(' ', '.') + extension
    }

    private fun splitExtension(name: String): Pair<String, String> {
        val extension = name.substringAfterLast('.', "")
        val isExtension = extension.length in 1..MAX_EXTENSION_LENGTH && name.length > extension.length + 1
        return if (isExtension) name.dropLast(extension.length + 1) to ".$extension" else name to ""
    }
}
