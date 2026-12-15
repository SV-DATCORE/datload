package com.svdatcore.datload.desktop.youtube.ytdlp

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

/**
 * a small program that behaves like yt-dlp: it talks, starts a child, then waits
 */
object FakeProgram {
    @JvmStatic
    fun main(args: Array<String>) {
        when (args[0]) {
            "talk" -> {
                println("héhé 音楽")
                System.err.println("ERROR: oups")
                print("no line break")
                System.out.flush()
                kotlin.system.exitProcess(3)
            }

            "environment" -> println(System.getenv(args[1]))
            "folder" -> println(System.getProperty("user.dir"))
            "wait" -> Thread.sleep(60_000)
            "parent" -> {
                val child = ProcessBuilder(command("wait")).start()
                println("${ProcessHandle.current().pid()} ${child.pid()}")
                Thread.sleep(60_000)
            }
        }
    }

    fun command(vararg args: String): List<String> = listOf(
        ProcessHandle.current().info().command().get(),
        "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
        "-cp", System.getProperty("java.class.path"),
        FakeProgram::class.java.name,
        *args,
    )
}

class SystemCommandRunnerTest : FunSpec({
    val runner = SystemCommandRunner()

    test("gives every line and the exit code") {
        val events = runner.run(FakeProgram.command("talk")).toList()
        events shouldContain CommandEvent.Line("héhé 音楽", isError = false)
        events shouldContain CommandEvent.Line("no line break", isError = false)
        events shouldContain CommandEvent.Line("ERROR: oups", isError = true)
        events.last() shouldBe CommandEvent.Exit(3)
    }

    test("passes the environment without showing it on the command line") {
        runner.run(FakeProgram.command("environment", "HTTPS_PROXY"), mapOf("HTTPS_PROXY" to "http://u:p@h:1"))
            .filterIsInstance<CommandEvent.Line>().toList().map { it.text } shouldBe listOf("http://u:p@h:1")
    }

    test("works in the folder of the program: a file put next to the user's documents is never run") {
        val program = File(FakeProgram.command("folder").first())
        runner.run(FakeProgram.command("folder"))
            .filterIsInstance<CommandEvent.Line>().toList().map { File(it.text) } shouldBe listOf(program.parentFile)
    }

    test("cancelling stops the program and its children before returning") {
        val pids = CompletableDeferred<List<Long>>()
        val job = launch(Dispatchers.Default) {
            runner.run(FakeProgram.command("parent")).collect { event ->
                if (event is CommandEvent.Line && !event.isError) pids.complete(event.text.split(' ').map(String::toLong))
            }
        }
        val running = withTimeout(30.seconds) { pids.await() }
        withTimeout(10.seconds) { job.cancelAndJoin() }
        ProcessHandle.of(running[0]).map { it.isAlive }.orElse(false) shouldBe false
        eventually(5.seconds) {
            ProcessHandle.of(running[1]).map { it.isAlive }.orElse(false) shouldBe false
        }
    }

    test("a program that does not exist is an IO error") {
        shouldThrow<IOException> { runner.run(listOf("C:/nowhere/nothing.exe")).toList() }
    }
})
