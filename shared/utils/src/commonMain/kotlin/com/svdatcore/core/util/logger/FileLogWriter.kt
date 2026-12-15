@file:OptIn(ExperimentalTime::class)

package com.svdatcore.core.util.logger

import co.touchlab.kermit.*
import com.svdatcore.core.util.createParentDirectories
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.datetime.format
import kotlinx.datetime.format.DateTimeComponents
import okio.*
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

internal open class FileLogWriter(
    private val config: FileLogWriterConfig,
    private val clock: Clock = Clock.System,
    private val messageStringFormatter: MessageStringFormatter = DefaultFormatter,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) : LogWriter() {

    @OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
    private val coroutineScope = CoroutineScope(
        newSingleThreadContext("FileLogWriter") +
                SupervisorJob() +
                CoroutineName("FileLogWriter") +
                CoroutineExceptionHandler { _, throwable ->
                    // can't log it, we're the logger -- print to standard error
                    println("FileLogWriter: Uncaught exception in writer coroutine")
                    throwable.printStackTrace()
                },
    )

    // a log must never block the app: when the file can't be written, the oldest messages are lost
    private val loggingChannel: Channel<Buffer> = Channel(
        capacity = WAITING_MESSAGES,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    init {
        coroutineScope.launch {
            writer()
        }
    }

    override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
        bufferLog(
            formatMessage(
                severity = severity,
                tag = Tag(tag),
                message = Message(message),
            ),
            throwable,
        )
    }

    private fun bufferLog(message: String, throwable: Throwable?) {
        val log = buildString {
            if (config.prependTimestamp) {
                append(clock.now().format(DateTimeComponents.Formats.ISO_DATE_TIME_OFFSET))
                append(" ")
            }
            appendLine(message)
            if (throwable != null) {
                appendLine(throwable.stackTraceToString())
            }
        }
        loggingChannel.trySend(Buffer().apply { writeUtf8(log) })
    }

    private fun formatMessage(severity: Severity, tag: Tag?, message: Message): String =
        messageStringFormatter.formatMessage(severity, if (config.logTag) tag else null, message)

    val logFilePath = config.logFile

    private fun openLogSink(): BufferedSink {
        logFilePath.createParentDirectories()
        archiveBigLog()
        return fileSystem
            .appendingSink(logFilePath)
            .buffer()
    }

    /** the messages of the previous sessions stay in the file, they can explain why the app was closed */
    private fun archiveBigLog() {
        val size = fileSystem.metadataOrNull(logFilePath)?.size ?: return
        if (size < config.maxSize) return
        val archive = logFilePath.parent?.resolve("${logFilePath.name}.old") ?: return
        try {
            fileSystem.atomicMove(logFilePath, archive)
        } catch (e: IOException) {
            // another process can have the file open: a log that is too big is better than no log
            println("FileLogWriter: can't archive $logFilePath: ${e.message}")
        }
    }

    private suspend fun writer() {
        while (currentCoroutineContext().isActive) {
            // the file is opened with the first message: a process that says nothing doesn't touch it
            val firstMessage = loggingChannel.receive()
            try {
                writeToFile(firstMessage)
            } catch (e: IOException) {
                // the problem can be temporary, like a full disk: the next message opens the file again
                println("FileLogWriter: can't write $logFilePath: ${e.message}")
            }
        }
    }

    private suspend fun writeToFile(firstMessage: Buffer) {
        openLogSink().use {
            it.writeMessage(firstMessage)
            while (currentCoroutineContext().isActive) {
                it.writeMessage(loggingChannel.receive())
            }
        }
    }

    private fun BufferedSink.writeMessage(message: Buffer) {
        write(message, message.size)
        flush()
    }

    private companion object {
        const val WAITING_MESSAGES = 1_000
    }
}

data class FileLogWriterConfig(
    val logFile: Path,
    val logTag: Boolean = true,
    val prependTimestamp: Boolean = true,
    /** in bytes, a bigger file is archived when the app starts */
    val maxSize: Long = 1024 * 1024,
)
