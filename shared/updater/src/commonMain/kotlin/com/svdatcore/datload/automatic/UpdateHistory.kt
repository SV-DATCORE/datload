package com.svdatcore.datload.automatic

import com.svdatcore.core.util.logger.appLogger
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** The last version that Datload has installed, or proposed, by itself. */
@Serializable
data class UpdateAttempt(
    val version: String,
    val count: Int,
    /** in milliseconds, since 1970 */
    val time: Long,
)

interface UpdateHistory {
    fun last(): UpdateAttempt?
    fun save(attempt: UpdateAttempt)
}

/** It must survive the end of the app: an installation that fails starts the old version again. */
class FileUpdateHistory(private val file: File) : UpdateHistory {
    override fun last(): UpdateAttempt? {
        if (!file.exists()) return null
        return try {
            Json.decodeFromString<UpdateAttempt>(file.readText())
        } catch (e: Exception) {
            appLogger.w(throwable = e) { "The history of the updates can't be read" }
            null
        }
    }

    override fun save(attempt: UpdateAttempt) {
        file.absoluteFile.parentFile.mkdirs()
        file.writeText(Json.encodeToString(attempt))
    }
}

internal fun UpdateHistory.attemptsFor(version: String) = last()?.takeIf { it.version == version }?.count ?: 0

/** for an attempt that was given up before anything was changed */
internal fun UpdateHistory.forgetLastAttempt() {
    last()?.let { save(it.copy(count = (it.count - 1).coerceAtLeast(0))) }
}

internal fun UpdateHistory.addAttemptFor(version: String, time: Long) {
    save(UpdateAttempt(version = version, count = attemptsFor(version) + 1, time = time))
}
