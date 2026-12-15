package com.svdatcore.datload.desktop.youtube.format

object YouTubeFileName {
    private const val FALLBACK = "YouTube"
    private const val MAX_BASE_LENGTH = 150
    private val forbidden = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
    private val spaces = Regex("""\s+""")

    // Windows opens a device instead of a file, even when one of these names is followed by a dot and anything else
    private val reservedOnWindows = Regex("""(?i)^(con|prn|aux|nul|com[0-9¹²³]|lpt[0-9¹²³]|conin\$|conout\$) *(?=\.|$)""")

    fun create(title: String, format: YouTubeFormat): String {
        val cleaned = title
            .replace(forbidden, " ")
            .replace(spaces, " ")
            .limitLength()
            .trim(' ', '.')
            .ifEmpty { FALLBACK }
        val base = cleaned.replace(reservedOnWindows) { "${it.groupValues[1]}_" }
        return "$base.${format.fileExtension}"
    }

    fun switchFormat(name: String, from: YouTubeFormat, to: YouTubeFormat): String {
        if (name.isBlank() || name.endsWith(".${to.fileExtension}", ignoreCase = true)) return name
        return "${name.removeSuffix(".${from.fileExtension}")}.${to.fileExtension}"
    }

    /**
     * used until the title is known
     */
    fun placeholder(videoId: String, format: YouTubeFormat): String = create("$FALLBACK $videoId", format)

    /**
     * a name that did not come from a title, it may even be the end of the link
     */
    fun ensureValid(name: String, videoId: String, format: YouTubeFormat): String {
        val extension = ".${format.fileExtension}"
        return when {
            name.isBlank() || videoId in name -> placeholder(videoId, format)
            name.endsWith(extension, ignoreCase = true) -> create(name.dropLast(extension.length), format)
            else -> create(name, format)
        }
    }

    private fun String.limitLength(): String {
        if (length <= MAX_BASE_LENGTH) return this
        val end = if (this[MAX_BASE_LENGTH - 1].isHighSurrogate()) MAX_BASE_LENGTH - 1 else MAX_BASE_LENGTH
        return take(end)
    }
}
