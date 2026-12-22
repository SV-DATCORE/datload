package com.svdatcore.datload.shared.torrent.engine

import com.svdatcore.core.downloader.connection.proxy.Proxy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

/**
 * How the torrents use the connection.
 *
 * @property clientName what the other people and the trackers see
 * @property downloadLimit bytes per second for all the torrents together, 0 for no limit
 * @property uploadLimit same as above for what is sent to the others. Sending is what makes the others send too, but
 * it must not slow down the rest of the connection
 * @property proxy asked each time a torrent starts, and after each of the [proxyChanges]
 * @property proxyChanges the user may turn on a proxy during a download
 * @property listenOn addresses where the others can reach the app, port 0 lets the system choose
 * @property findsPeers look for people without any tracker, on internet and on the local network
 */
class TorrentNetwork(
    val clientName: String,
    val downloadLimit: Flow<Long> = flowOf(0),
    val uploadLimit: Int = DEFAULT_UPLOAD_LIMIT,
    val proxy: suspend () -> Proxy? = { null },
    val proxyChanges: Flow<Unit> = emptyFlow(),
    val listenOn: String = "0.0.0.0:0,[::]:0",
    val findsPeers: Boolean = true,
) {
    private companion object {
        const val DEFAULT_UPLOAD_LIMIT = 256 * 1024
    }
}
