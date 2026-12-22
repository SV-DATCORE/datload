package com.svdatcore.datload.shared.torrent.engine.libtorrent

import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.SettingsPack
import com.frostwire.jlibtorrent.swig.settings_pack.bool_types
import com.frostwire.jlibtorrent.swig.settings_pack.int_types
import com.frostwire.jlibtorrent.swig.settings_pack.string_types
import com.svdatcore.core.downloader.connection.proxy.Proxy
import com.svdatcore.core.downloader.connection.proxy.ProxyType
import com.svdatcore.datload.shared.torrent.engine.TorrentNetwork
import com.frostwire.jlibtorrent.ProxyType as EngineProxyType

/**
 * @param proxy when there is one, nothing may go around it: the user may rely on it to stay private
 */
internal fun settingsOf(network: TorrentNetwork, proxy: Proxy?): SettingsPack {
    // an HTTP proxy can't carry the messages that are used to find people or by the uTP protocol
    val onlyTcp = proxy?.type == ProxyType.HTTP
    return SettingsPack().apply {
        listenInterfaces(network.listenOn)
        uploadRateLimit(network.uploadLimit)
        // the limit is for the data only: with the acknowledgements of what is received, it would stop the downloads
        // at about 9 MB/s
        setBoolean(bool_types.rate_limit_ip_overhead.swigValue(), false)
        // Allow slow links to connect without making other tracker tiers wait in line.
        setBoolean(bool_types.announce_to_all_tiers.swigValue(), true)
        setInteger(int_types.tracker_receive_timeout.swigValue(), 30)
        setInteger(int_types.tracker_completion_timeout.swigValue(), 45)
        setInteger(int_types.peer_connect_timeout.swigValue(), 45)
        setInteger(int_types.handshake_timeout.swigValue(), 45)
        // The default. libtorrent multiplies this delay by (failures + 1) and forgets a peer after 3 failures: with 8,
        // a peer that was away for two minutes was never called again.
        setInteger(int_types.min_reconnect_time.swigValue(), 60)
        // The first uTP packet uses milliseconds. Keep TCP fallback reasonably fast.
        setInteger(int_types.utp_connect_timeout.swigValue(), 6_000)
        userAgent(network.clientName)
        setString(string_types.peer_fingerprint.swigValue(), SessionManager.peerFingerprint(FINGERPRINT))
        setEnableDht(network.findsPeers && !onlyTcp)
        setEnableLsd(network.findsPeers && proxy == null)
        setBoolean(bool_types.enable_outgoing_utp.swigValue(), !onlyTcp)
        setBoolean(bool_types.enable_incoming_utp.swigValue(), !onlyTcp)
        // these ones open a port of the router
        setBoolean(bool_types.enable_upnp.swigValue(), false)
        setBoolean(bool_types.enable_natpmp.swigValue(), false)
        useProxy(proxy)
    }
}

private fun SettingsPack.useProxy(proxy: Proxy?) {
    proxyType(engineTypeOf(proxy))
    proxyHostname(proxy?.host.orEmpty())
    proxyPort(proxy?.port ?: 0)
    proxyUsername(proxy?.username.orEmpty())
    proxyPassword(proxy?.password.orEmpty())
    proxyHostnames(true)
    proxyPeerConnections(true)
    proxyTrackerConnections(true)
    // the messages must not contain what the proxy hides
    setBoolean(bool_types.anonymous_mode.swigValue(), proxy != null)
}

private fun engineTypeOf(proxy: Proxy?): EngineProxyType {
    val hasUser = !proxy?.username.isNullOrEmpty()
    return when (proxy?.type) {
        null -> EngineProxyType.NONE
        ProxyType.HTTP -> if (hasUser) EngineProxyType.HTTP_PW else EngineProxyType.HTTP
        ProxyType.SOCKS -> if (hasUser) EngineProxyType.SOCKS5_PW else EngineProxyType.SOCKS5
    }
}

private const val FINGERPRINT = "DL"
