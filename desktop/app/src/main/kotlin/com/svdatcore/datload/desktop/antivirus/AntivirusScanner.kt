package com.svdatcore.datload.desktop.antivirus

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

sealed interface ScanResult {
    data object Clean : ScanResult

    /** @property name null when the antivirus does not say it */
    data class Threat(val name: String?) : ScanResult

    /** The file may be dangerous, nobody knows. */
    data class NotScanned(val reason: String) : ScanResult
}

class AntivirusScanner(private val timeout: Duration = 30.minutes) {
    // an antivirus uses the whole disk
    private val oneAtATime = Mutex()

    suspend fun scan(command: AntivirusCommand, file: File): ScanResult = oneAtATime.withLock {
        if (!file.exists()) return ScanResult.NotScanned("the file is not there anymore")
        try {
            run(command.forFile(file), command.threatCode)
        } catch (e: IOException) {
            ScanResult.NotScanned(e.message.orEmpty())
        }
    }

    private suspend fun run(command: List<String>, threatCode: Int?): ScanResult = coroutineScope {
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        try {
            process.outputStream.close()
            // read during the scan: the antivirus would wait for it once the pipe is full
            val output = async(Dispatchers.IO) { process.inputStream.bufferedReader().readText().take(MAX_OUTPUT) }
            val isFinished = runInterruptible(Dispatchers.IO) {
                process.waitFor(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)
            }
            if (isFinished) {
                resultOf(process.exitValue(), output.await(), threatCode)
            } else {
                ScanResult.NotScanned("the antivirus did not answer")
            }
        } finally {
            process.destroyForcibly()
        }
    }

    companion object {
        private const val MAX_OUTPUT = 100_000
        private val DEFENDER_FAILURE = Regex("failed with hr = (\\S+)", RegexOption.IGNORE_CASE)
        private val DEFENDER_THREAT = Regex("^\\s*Threat\\s*:\\s*(\\S.*?)\\s*$", RegexOption.MULTILINE)
        private val CLAM_AV_THREAT = Regex(": (\\S.*) FOUND\\s*$", RegexOption.MULTILINE)

        /** Every antivirus says 0 for a file without danger. Defender has a single code for a threat and a failure. */
        internal fun resultOf(exitCode: Int, output: String, threatCode: Int? = null): ScanResult {
            if (exitCode == 0) return ScanResult.Clean
            val threat = (DEFENDER_THREAT.find(output) ?: CLAM_AV_THREAT.find(output))?.groupValues?.get(1)
            if (threat != null) return ScanResult.Threat(threat)
            val failure = DEFENDER_FAILURE.find(output)?.groupValues?.get(1)?.trimEnd('.')
            return when {
                failure != null -> ScanResult.NotScanned(failure)
                threatCode != null && exitCode != threatCode -> ScanResult.NotScanned("code $exitCode")
                else -> ScanResult.Threat(null)
            }
        }
    }
}
