package com.svdatcore.datload.shared.torrent.engine.libtorrent

import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.SessionParams
import com.frostwire.jlibtorrent.SettingsPack
import com.frostwire.jlibtorrent.TorrentBuilder
import com.frostwire.jlibtorrent.TorrentInfo
import java.io.File
import java.net.ServerSocket

/**
 * Somebody who has the whole torrent, on this computer: nothing goes out to the internet.
 */
class TestSeeder(private val files: File) : AutoCloseable {
    private val port = ServerSocket(0).use { it.localPort }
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

    override fun close() = session.stop()
}
