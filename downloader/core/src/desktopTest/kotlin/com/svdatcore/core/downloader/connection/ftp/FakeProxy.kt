package com.svdatcore.core.downloader.connection.ftp

import java.io.Closeable
import java.io.DataInputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import kotlin.concurrent.thread

/** A proxy in front of this computer, the only one which knows where the name of a server leads. */
internal class FakeProxy(
    private val isSocks: Boolean,
    private val requiredAuthorization: String? = null,
) : Closeable {
    private val server = ServerSocket(0, 50, localhost)
    private val sockets = Collections.synchronizedList(mutableListOf<Closeable>(server))
    val port: Int get() = server.localPort

    /** the machines that were asked */
    val targets: MutableList<String> = Collections.synchronizedList(mutableListOf())

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                sockets += client
                thread(isDaemon = true) {
                    runCatching { if (isSocks) serveSocks(client) else serveHttp(client) }
                    client.close()
                }
            }
        }
    }

    private fun serveHttp(client: Socket) {
        val input = client.getInputStream()
        val head = buildString { while (!endsWith("\r\n\r\n")) append(input.read().toChar()) }
        val target = head.substringAfter("CONNECT ").substringBefore(' ')
        if (requiredAuthorization != null && "Proxy-Authorization: $requiredAuthorization\r\n" !in head) {
            return client.getOutputStream().write("HTTP/1.1 407 no\r\n\r\n".toByteArray())
        }
        relay(client, target.substringBeforeLast(':'), target.substringAfterLast(':').toInt()) {
            "HTTP/1.1 200 ok\r\nVia: test\r\n\r\n".toByteArray()
        }
    }

    private fun serveSocks(client: Socket) {
        val input = DataInputStream(client.getInputStream())
        input.readByte()
        input.skipNBytes(input.readUnsignedByte().toLong())
        client.getOutputStream().write(byteArrayOf(5, 0))
        input.skipNBytes(3)
        check(input.readByte().toInt() == 3) { "the client has searched the address itself" }
        val host = input.readNBytes(input.readUnsignedByte()).decodeToString()
        relay(client, host, input.readUnsignedShort()) { byteArrayOf(5, 0, 0, 1, 127, 0, 0, 1, 0, 0) }
    }

    private fun relay(client: Socket, host: String, port: Int, answer: () -> ByteArray) {
        targets += "$host:$port"
        Socket(localhost, port).use { server ->
            sockets += server
            client.getOutputStream().write(answer())
            thread(isDaemon = true) {
                runCatching { client.getInputStream().transferTo(server.getOutputStream()) }
                runCatching { server.close() }
            }
            server.getInputStream().transferTo(client.getOutputStream())
        }
    }

    override fun close() = synchronized(sockets) { sockets.toList() }.forEach { runCatching { it.close() } }
}
