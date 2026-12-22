package com.svdatcore.core.downloader.connection.ftp

import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

internal val localhost: InetAddress = InetAddress.getByName("127.0.0.1")

/** A real server which only knows what a download needs, and which can behave badly. */
internal class FakeFtpServer(
    private val files: Map<String, ByteArray>,
    private val account: Pair<String, String>? = null,
    private val supportsRestart: Boolean = true,
    private val supportsSize: Boolean = true,
    private val supportsEpsv: Boolean = true,
    private val maxConnections: Int = Int.MAX_VALUE,
    private val tooManyConnectionsReply: String = "421 There are too many connections",
    /** the transfer of a file stops there */
    private val cutAfter: Int? = null,
    /** the data comes this slowly */
    private val pauseBetweenBlocks: Long = 0,
) : Closeable {
    private val server = ServerSocket(0, 50, localhost)
    private val sockets = Collections.synchronizedList(mutableListOf<Closeable>(server))
    private val connections = AtomicInteger()
    val commands: MutableList<String> = Collections.synchronizedList(mutableListOf())
    val port: Int get() = server.localPort

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                sockets += socket
                thread(isDaemon = true) { runCatching { serve(socket) } }
            }
        }
    }

    private fun serve(control: Socket) = control.use {
        val reader = control.getInputStream().bufferedReader()
        fun reply(text: String) = control.getOutputStream().run {
            write("$text\r\n".toByteArray())
            flush()
        }
        if (connections.incrementAndGet() > maxConnections) {
            connections.decrementAndGet()
            return@use reply(tooManyConnectionsReply)
        }
        try {
            reply("220 ready")
            Conversation(::reply).run {
                while (true) answer(reader.readLine() ?: break)
            }
        } finally {
            connections.decrementAndGet()
        }
    }

    private inner class Conversation(private val reply: (String) -> Unit) {
        private var user = ""
        private var isLoggedIn = false
        private var offset = 0
        private var data: ServerSocket? = null

        fun answer(line: String) {
            commands += line
            val command = line.substringBefore(' ').uppercase()
            val argument = line.substringAfter(' ', "")
            when {
                command == "USER" -> {
                    user = argument
                    reply("331 password please")
                }

                command == "PASS" -> {
                    isLoggedIn = account == null || account == user to argument
                    reply(if (isLoggedIn) "230 welcome" else "530 Login incorrect")
                }

                !isLoggedIn -> reply("530 Not logged in")
                command == "TYPE" -> reply("200 binary")
                command == "OPTS" -> reply("200 done")
                command == "SIZE" && !supportsSize -> reply("502 what?")
                command == "SIZE" -> reply(files[argument]?.let { "213 ${it.size}" } ?: "550 no such file")
                command == "MDTM" -> reply(if (argument in files) "213 20240229123456" else "550 no such file")
                command == "REST" && !supportsRestart -> reply("502 what?")
                command == "REST" -> {
                    offset = argument.toInt()
                    reply("350 restarting")
                }

                command == "EPSV" && !supportsEpsv -> reply("500 what?")
                command == "EPSV" -> reply("229 entering (|||${openData()}|)")
                // the address is the one of another machine, as behind a router
                command == "PASV" -> openData().let { reply("227 entering (10,9,8,7,${it / 256},${it % 256})") }
                command == "RETR" -> send(files[argument])
                else -> reply("502 what?")
            }
        }

        private fun openData(): Int = ServerSocket(0, 1, localhost).also {
            sockets += it
            data = it
        }.localPort

        private fun send(file: ByteArray?) {
            if (file == null) return reply("550 no such file")
            reply("150 here it comes")
            val content = file.copyOfRange(offset, file.size)
            offset = 0
            val isComplete = runCatching {
                data!!.accept().also { sockets += it }.use { socket ->
                    content.take(cutAfter ?: content.size).toByteArray().inputStream().run {
                        val block = ByteArray(16 * 1024)
                        while (true) {
                            val size = read(block)
                            if (size == -1) break
                            socket.getOutputStream().write(block, 0, size)
                            if (pauseBetweenBlocks > 0) Thread.sleep(pauseBetweenBlocks)
                        }
                    }
                }
            }.isSuccess && cutAfter == null
            reply(if (isComplete) "226 done" else "426 transfer aborted")
        }
    }

    override fun close() = synchronized(sockets) { sockets.toList() }.forEach { runCatching { it.close() } }
}
