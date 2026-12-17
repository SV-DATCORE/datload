package com.svdatcore.datload.shared.torrent.engine

import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.Proxy
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategyProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyType
import com.svdatcore.core.downloader.connection.proxy.SystemProxySelectorProvider
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import java.net.InetSocketAddress
import java.net.Proxy as JavaProxy
import java.net.ProxySelector
import java.net.URI

/**
 * Finds the proxy of the torrents in the settings of the app.
 *
 * Those settings choose a proxy for each website, but a torrent talks to many computers that have no name: they get
 * the proxy of a website that is in no list of exceptions.
 */
class TorrentProxy(
    private val strategyProvider: ProxyStrategyProvider,
    private val systemProvider: SystemProxySelectorProvider,
    private val scriptProvider: AutoConfigurableProxyProvider,
) {
    /**
     * @return null to connect directly
     * @throws TorrentException
     */
    fun current(): Proxy? {
        return when (val strategy = strategyProvider.getProxyStrategyFor(anyWebsite.toString())) {
            ProxyStrategy.Direct -> null
            is ProxyStrategy.ManualProxy -> strategy.proxy
            ProxyStrategy.UseSystem -> systemProvider.getSystemProxySelector()?.chosenProxy()
            is ProxyStrategy.ByScript -> {
                val selector = scriptProvider.getAutoConfigurableProxy(strategy.scriptPath)
                    ?: throw TorrentException(TorrentFailure.PROXY_UNKNOWN, "Can't read the script of the proxy")
                selector.chosenProxy()
            }
        }
    }

    private fun ProxySelector.chosenProxy(): Proxy? {
        val chosen = select(anyWebsite)?.firstOrNull() ?: return null
        val address = chosen.address() as? InetSocketAddress ?: return null
        val type = when (chosen.type()) {
            JavaProxy.Type.HTTP -> ProxyType.HTTP
            JavaProxy.Type.SOCKS -> ProxyType.SOCKS
            JavaProxy.Type.DIRECT, null -> return null
        }
        return Proxy(type, address.hostString, address.port, username = null, password = null)
    }

    private companion object {
        // this name can't exist, see RFC 2606
        val anyWebsite = URI("https://torrent.invalid/")
    }
}
