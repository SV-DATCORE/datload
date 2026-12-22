package com.svdatcore.datload.shared.torrent.engine.libtorrent

import com.frostwire.jlibtorrent.AddTorrentParams
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.SessionParams
import com.frostwire.jlibtorrent.SettingsPack
import com.frostwire.jlibtorrent.swig.settings_pack.bool_types
import com.frostwire.jlibtorrent.swig.settings_pack.int_types
import com.svdatcore.core.downloader.connection.proxy.Proxy
import com.svdatcore.core.downloader.connection.proxy.ProxyType
import com.svdatcore.datload.shared.torrent.engine.TorrentNetwork
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import com.frostwire.jlibtorrent.ProxyType as EngineProxyType

class LibtorrentSettingsTest : FunSpec({
    fun proxy(type: ProxyType, user: String? = null) = Proxy(type, "proxy.example", 1080, user, user?.let { "secret" })
    fun settings(proxy: Proxy?) = settingsOf(TorrentNetwork("Datload/1.0"), proxy)
    fun SettingsPack.has(type: bool_types) = getBoolean(type.swigValue())

    test("the running engine allows slow peer and tracker connections") {
        val local = TorrentNetwork("test", listenOn = "127.0.0.1:0", findsPeers = false)
        val session = SessionManager()
        try {
            session.start(SessionParams(settingsOf(local, null)))
            val active = session.settings()
            active.getInteger(int_types.peer_connect_timeout.swigValue()) shouldBe 45
            active.getInteger(int_types.handshake_timeout.swigValue()) shouldBe 45
            active.getInteger(int_types.min_reconnect_time.swigValue()) shouldBe 60
            active.getInteger(int_types.utp_connect_timeout.swigValue()) shouldBe 6_000
            active.getInteger(int_types.tracker_receive_timeout.swigValue()) shouldBe 30
            active.getInteger(int_types.tracker_completion_timeout.swigValue()) shouldBe 45
        } finally {
            session.stop()
        }
    }

    test("never opens a port of the router") {
        val settings = settings(proxy = null)
        settings.has(bool_types.enable_upnp) shouldBe false
        settings.has(bool_types.enable_natpmp) shouldBe false
        settings.has(bool_types.enable_dht) shouldBe true
        settings.has(bool_types.enable_lsd) shouldBe true
        settings.has(bool_types.anonymous_mode) shouldBe false
        settings.proxyType() shouldBe EngineProxyType.NONE
    }

    test("nothing goes around an HTTP proxy") {
        val settings = settings(proxy(ProxyType.HTTP))
        settings.proxyType() shouldBe EngineProxyType.HTTP
        listOf(
            bool_types.enable_dht, bool_types.enable_lsd,
            bool_types.enable_outgoing_utp, bool_types.enable_incoming_utp,
        ).forEach { settings.has(it) shouldBe false }
        settings.has(bool_types.proxy_peer_connections) shouldBe true
        settings.has(bool_types.proxy_tracker_connections) shouldBe true
        settings.has(bool_types.proxy_hostnames) shouldBe true
        // the address of the computer is not written in the messages either
        settings.has(bool_types.anonymous_mode) shouldBe true
    }

    test("a SOCKS proxy carries everything but the local network") {
        val settings = settings(proxy(ProxyType.SOCKS, user = "me"))
        settings.proxyType() shouldBe EngineProxyType.SOCKS5_PW
        settings.has(bool_types.enable_dht) shouldBe true
        settings.has(bool_types.enable_lsd) shouldBe false
    }

    test("the proxy without a password") {
        settings(proxy(ProxyType.SOCKS)).proxyType() shouldBe EngineProxyType.SOCKS5
        settings(proxy(ProxyType.HTTP, user = "me")).proxyType() shouldBe EngineProxyType.HTTP_PW
    }

    test("the limit of the upload does not slow down the downloads") {
        settings(proxy = null).has(bool_types.rate_limit_ip_overhead) shouldBe false
    }

    test("a silent tracker does not delay the other ones") {
        settings(proxy = null).has(bool_types.announce_to_all_tiers) shouldBe true

        val magnet = AddTorrentParams.parseMagnetUri(
            "magnet:?xt=urn:btih:${"a".repeat(40)}&tr=udp%3A%2F%2Fa.example%3A1&tr=udp%3A%2F%2Fb.example%3A1"
        )
        val params = AddTorrentParams.createInstance().apply { trackers(listOf("udp://b.example:1")) }
        params.addPeopleOf(magnet)

        params.trackers().zip(params.trackerTiers()).toMap() shouldBe
                mapOf("udp://a.example:1" to 0, "udp://b.example:1" to 1)
    }

    test("a speed limit too large for the engine is no problem") {
        LibtorrentSession.limitOf(0) shouldBe 0
        LibtorrentSession.limitOf(-1) shouldBe 0
        LibtorrentSession.limitOf(Long.MAX_VALUE) shouldBe Int.MAX_VALUE
    }
})
