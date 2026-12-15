package com.svdatcore.datload.updateapplier

import java.io.File
import java.security.MessageDigest

private val Sha256Digest = Regex("sha256:([0-9a-f]{64})", RegexOption.IGNORE_CASE)

/**
 * An update replaces the app, so its file must be exactly the published one.
 *
 * @param expectedDigest what GitHub gives for every file of a release, like `sha256:<64 hexadecimal digits>`.
 * Without it nothing can be verified, then the update is refused too.
 */
internal fun requirePublishedFile(file: File, expectedDigest: String?) {
    val expected = expectedDigest?.let(Sha256Digest::matchEntire)?.groupValues?.get(1)
    requireNotNull(expected) {
        "This update can't be verified! Please update it manually"
    }
    require(sha256Of(file).equals(expected, ignoreCase = true)) {
        "The downloaded update is not the published one! Please try again"
    }
}

private fun sha256Of(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
