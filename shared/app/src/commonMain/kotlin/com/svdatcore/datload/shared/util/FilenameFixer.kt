package com.svdatcore.datload.shared.util

import com.svdatcore.core.util.FileNameValidator
import com.svdatcore.core.util.ifThen
import com.svdatcore.core.util.platform.Platform

/**
 * This utility class removes characters that are not supported by the current OS.
 *
 * If additional modifications are required, it may be better to create a separate class for each platform.
 */
object FilenameFixer {
    private const val DEFAULT_REPLACEMENT_CHAR = "_"

    // it leaves some room for a number, or for the extension of the unfinished files
    private const val SHORTENED_LENGTH = 200
    private const val MAX_EXTENSION_LENGTH = 16

    /** @return a name that [FileNameValidator] accepts, or an empty one when there is nothing to keep */
    fun fix(name: String, platform: Platform = Platform.getCurrentPlatform()): String {
        return buildString {
            name.forEach { char ->
                append(
                    if (FileNameValidator.isIllegalChar(char, platform)) {
                        DEFAULT_REPLACEMENT_CHAR
                    } else {
                        char
                    }
                )
            }
        }
            // not only above the limit: a character may be added below
            .ifThen(FileNameValidator.lengthOf(name, platform) >= FileNameValidator.MAX_LENGTH) {
                shorten(this, platform)
            }
            .ifThen(platform == Platform.Desktop.Windows) {
                trimEnd(' ', '.')
                    .replace(FileNameValidator.reservedOnWindows) { "${it.groupValues[1]}$DEFAULT_REPLACEMENT_CHAR" }
            }
            .ifThen(name == "." || name == "..") {
                replace(".", DEFAULT_REPLACEMENT_CHAR)
            }
    }

    private fun shorten(name: String, platform: Platform): String {
        val extension = name.substringAfterLast('.', "")
            .takeIf { it.length in 1..MAX_EXTENSION_LENGTH }
            ?.let { ".$it" }.orEmpty()
        val maxLength = SHORTENED_LENGTH - FileNameValidator.lengthOf(extension, platform)
        var base = name.dropLast(extension.length).take(maxLength)
        while (base.last().isHighSurrogate() || FileNameValidator.lengthOf(base, platform) > maxLength) {
            base = base.dropLast(1)
        }
        return base + extension
    }
}
