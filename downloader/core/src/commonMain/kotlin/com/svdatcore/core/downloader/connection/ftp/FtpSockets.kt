package com.svdatcore.core.downloader.connection.ftp

import okhttp3.internal.closeQuietly
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.SocketAddress
import java.net.SocketException
import javax.net.SocketFactory

/**
 * Makes the sockets of one session: the one of the commands, then the ones of the files.
 *
 * It remembers them, so that any thread can close them during a read.
 *
 * @param host behind a proxy, the only machine to which the sockets are allowed to connect
 */
internal class FtpSocketFactory(
    private val route: FtpRoute,
    private val host: String,
) : SocketFactory() {
    private val sockets = mutableListOf<Socket>()
    private var isClosed = false

    override fun createSocket(): Socket {
        val socket = when (route.proxy.type()) {
            Proxy.Type.HTTP -> HttpTunnelSocket(route, host)
            Proxy.Type.SOCKS -> SocksSocket(route.proxy, host)
            Proxy.Type.DIRECT, null -> Socket(Proxy.NO_PROXY)
        }
        synchronized(sockets) {
            if (isClosed) {
                socket.closeQuietly()
                throw SocketException("the session is closed")
            }
            sockets += socket
        }
        return socket
    }

    fun closeAll() {
        val opened = synchronized(sockets) {
            isClosed = true
            sockets.toList()
        }
        opened.forEach { it.closeQuietly() }
    }

    override fun createSocket(host: String, port: Int): Socket = unsupported()
    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket = unsupported()
    override fun createSocket(host: InetAddress, port: Int): Socket = unsupported()
    override fun createSocket(
        address: InetAddress,
        port: Int,
        localAddress: InetAddress,
        localPort: Int,
    ): Socket = unsupported()

    private fun unsupported(): Nothing = throw UnsupportedOperationException("a socket is connected in a second time")
}

private fun portOf(endpoint: SocketAddress): Int = (endpoint as InetSocketAddress).port

/** The proxy finds the address of the server itself, it may be the only one able to do it. */
private class SocksSocket(proxy: Proxy, private val host: String) : Socket(proxy) {
    private var target: InetAddress? = null

    override fun connect(endpoint: SocketAddress, timeout: Int) {
        target = (endpoint as InetSocketAddress).address
        super.connect(InetSocketAddress.createUnresolved(host, endpoint.port), timeout)
    }

    override fun getInetAddress(): InetAddress? = target
}

/** Asks an HTTP proxy to open a tunnel to the server, as for the https links. */
private class HttpTunnelSocket(private val route: FtpRoute, private val host: String) : Socket(Proxy.NO_PROXY) {
    private var target: InetAddress? = null

    override fun connect(endpoint: SocketAddress, timeout: Int) {
        super.connect(findProxy(), timeout)
        // the timeout of a read does not exist yet, and the proxy may never answer
        soTimeout = timeout
        openTunnel(portOf(endpoint))
        target = (endpoint as InetSocketAddress).address
    }

    override fun getInetAddress(): InetAddress? = target

    /** the system gives addresses which are not resolved yet */
    private fun findProxy(): InetSocketAddress {
        val address = route.proxy.address() as InetSocketAddress
        return if (address.isUnresolved) InetSocketAddress(address.hostString, address.port) else address
    }

    private fun openTunnel(port: Int) {
        val target = "${if (':' in host) "[$host]" else host}:$port"
        val request = buildString {
            append("CONNECT $target HTTP/1.1\r\n")
            append("Host: $target\r\n")
            route.authorization?.let { append("Proxy-Authorization: $it\r\n") }
            append("\r\n")
        }
        getOutputStream().apply {
            write(request.toByteArray(Charsets.ISO_8859_1))
            flush()
        }
        val statusLine = readHead(getInputStream()).lineSequence().first()
        val status = statusLine.split(' ').getOrNull(1)?.toIntOrNull()
        if (status !in 200..299) {
            throw IOException("the proxy refused to open a tunnel to the FTP server: ${status ?: "unknown answer"}")
        }
    }

    /** One byte at a time: what follows the answer of the proxy already comes from the FTP server. */
    private fun readHead(input: InputStream): String {
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) {
            val byte = input.read()
            if (byte == -1) throw IOException("the proxy closed the connection")
            if (head.length >= MAX_HEAD_SIZE) throw IOException("the answer of the proxy is too long")
            head.append(byte.toChar())
        }
        return head.toString()
    }

    private companion object {
        const val MAX_HEAD_SIZE = 16 * 1024
    }
}
