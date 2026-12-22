package com.svdatcore.core.util

import com.svdatcore.core.util.platform.Platform

object FileNameValidator {
    const val MAX_LENGTH = 255

    // Windows opens a device instead of a file, even when one of these names is followed by a dot and anything else
    val reservedOnWindows = Regex("""(?i)^(con|prn|aux|nul|com[1-9¹²³]|lpt[1-9¹²³]|conin\$|conout\$) *(?=\.|$)""")

    /**
     * The disk is not asked: the answer would depend on the files of the current folder.
     */
    fun isValidFileName(name: String, platform: Platform = Platform.getCurrentPlatform()): Boolean {
        return when {
            name.isEmpty() || name == "." || name == ".." -> false
            name.any { isIllegalChar(it, platform) } -> false
            lengthOf(name, platform) > MAX_LENGTH -> false
            platform == Platform.Desktop.Windows ->
                name.last() != ' ' && name.last() != '.' && !reservedOnWindows.containsMatchIn(name)

            else -> true
        }
    }

    fun isIllegalChar(char: Char, platform: Platform): Boolean {
        return char == '/' || char == '\u0000' || when (platform) {
            Platform.Desktop.Windows -> char < ' ' || char in "<>:\"\\|?*"
            Platform.Desktop.MacOS -> char == ':'
            Platform.Desktop.Linux,
            Platform.Android,
                -> false
        }
    }

    /** what [MAX_LENGTH] limits: Linux and Android count the bytes, an accented letter has two of them */
    fun lengthOf(name: String, platform: Platform): Int {
        return when (platform) {
            Platform.Desktop.Windows,
            Platform.Desktop.MacOS,
                -> name.length

            Platform.Desktop.Linux,
            Platform.Android,
                -> name.encodeToByteArray().size
        }
    }
}
