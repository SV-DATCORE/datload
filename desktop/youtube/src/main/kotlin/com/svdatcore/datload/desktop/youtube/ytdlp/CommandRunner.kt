package com.svdatcore.datload.desktop.youtube.ytdlp

import com.svdatcore.core.util.withoutJPackageEnvVariable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

sealed interface CommandEvent {
    data class Line(val text: String, val isError: Boolean) : CommandEvent
    data class Exit(val code: Int) : CommandEvent
}

/**
 * the program exists or not, but the system refuses to run it
 */
class ProgramStartException(program: String, cause: IOException) : IOException("$program can't be started", cause)

interface CommandRunner {
    /**
     * Starts the program when the flow is collected and stops it, with its children, when the collection is cancelled.
     * It works in its own folder, so the paths in [command] have to be absolute.
     * @param environment variables to add, a place for the values that must not be visible on the command line
     */
    fun run(command: List<String>, environment: Map<String, String> = emptyMap()): Flow<CommandEvent>
}

/**
 * Windows looks for programs and libraries in the current folder. The one the application was started from may be
 * full of downloaded files, the one of the program is as safe as the program itself.
 */
internal fun folderOf(program: File): File? = program.absoluteFile.parentFile

class SystemCommandRunner : CommandRunner {
    private val running: MutableSet<Process> = ConcurrentHashMap.newKeySet()

    init {
        // closing the application does not cancel the coroutines, and Windows keeps orphans alive
        Runtime.getRuntime().addShutdownHook(Thread { running.forEach(::killTree) })
    }

    override fun run(command: List<String>, environment: Map<String, String>): Flow<CommandEvent> = channelFlow {
        val process = start(command, environment)
        val readers = listOf(
            launch { sendLines(process.inputStream, isError = false) },
            launch { sendLines(process.errorStream, isError = true) },
        )
        try {
            readers.joinAll()
            send(CommandEvent.Exit(process.waitFor()))
        } finally {
            // the readers are blocked until the program ends, so it has to be stopped for the flow to complete
            stop(process)
        }
    }.flowOn(Dispatchers.IO)

    private fun start(command: List<String>, environment: Map<String, String>): Process {
        val builder = ProcessBuilder(command)
            .directory(folderOf(File(command.first())))
            .withoutJPackageEnvVariable()
            .apply { environment().putAll(environment) }
        val process = try {
            builder.start()
        } catch (e: IOException) {
            throw ProgramStartException(command.first(), e)
        }
        running += process
        process.outputStream.close()
        return process
    }

    private suspend fun ProducerScope<CommandEvent>.sendLines(stream: InputStream, isError: Boolean) {
        try {
            stream.bufferedReader().use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    send(CommandEvent.Line(line, isError))
                }
            }
        } catch (_: IOException) {
            // the program was stopped while its output was being read
        }
    }

    private fun stop(process: Process) {
        // a child may still hold the file it was writing, which is about to be deleted
        val exits = (killTree(process) + process.toHandle()).map { it.onExit() }
        try {
            CompletableFuture.allOf(*exits.toTypedArray()).get(STOP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (_: TimeoutException) {
            // the system does not manage to stop one of them
        }
        running -= process
    }

    /**
     * @return the children, which can't be found any more from [process]
     */
    private fun killTree(process: Process): List<ProcessHandle> {
        // the children first: once their parent is gone nothing links them to it
        val children = process.descendants().toList()
        process.destroyForcibly()
        children.forEach { it.destroyForcibly() }
        return children
    }

    private companion object {
        const val STOP_TIMEOUT_SECONDS = 5L
    }
}
