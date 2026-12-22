package com.svdatcore.datload.shared.torrent.engine.libtorrent

import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.SessionParams
import com.frostwire.jlibtorrent.SettingsPack
import com.frostwire.jlibtorrent.TorrentBuilder
import com.frostwire.jlibtorrent.TorrentInfo
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket

/**
 * Somebody who has the whole torrent, on this computer: nothing goes out to the internet.
 *
 * @param port the one of a previous seeder when it comes back
 */
class TestSeeder(private val files: File, val port: Int = findFreePort()) : AutoCloseable {
    val content: ByteArray = TorrentBuilder().path(files).generate().entry().bencode()
    private val info = TorrentInfo(content)
    private val session = SessionManager().apply {
        start(SessionParams(SettingsPack().apply {
            listenInterfaces("127.0.0.1:$port")
            setEnableDht(false)
            setEnableLsd(false)
        }))
        download(info, files.parentFile)
        // it refuses the connections while it reads its files
        while (find(info.infoHashes().best)?.status()?.isSeeding != true) Thread.sleep(20)
    }
    val magnet = "magnet:?xt=urn:btih:${info.infoHashV1().toHex()}&dn=${files.name}&x.pe=127.0.0.1:$port"

    init {
        // the engine takes the next port without a word when this one is used, and nobody would look for it there
        val usedPort = session.swig().listen_port()
        if (usedPort != port) {
            close()
            error("the port $port is already used, the seeder listens to $usedPort instead")
        }
    }

    override fun close() = session.stop()

    private companion object {
        /** below the ones that Windows, Linux and macOS give by themselves */
        val PORTS = 20_000 until 30_000
        const val MAX_TRIES = 100

        /** Another program can't be given this port while the seeder is away. */
        fun findFreePort(): Int = generateSequence { PORTS.random() }.take(MAX_TRIES).first { port ->
            runCatching { ServerSocket(port, 1, InetAddress.getByName("127.0.0.1")).close() }.isSuccess
        }
    }
}
