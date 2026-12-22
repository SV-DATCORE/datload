package com.svdatcore.core.downloader.connection.ftp

import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyScriptException
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategyProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyType
import com.svdatcore.core.downloader.connection.proxy.SystemProxySelectorProvider
import com.svdatcore.core.util.FtpLink
import okhttp3.Credentials
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.URI

/**
 * How to reach a server.
 *
 * @param authorization what an HTTP proxy asks before it opens a tunnel
 */
internal data class FtpRoute(val proxy: Proxy, val authorization: String? = null) {
    companion object {
        val Direct = FtpRoute(Proxy.NO_PROXY)
    }
}

/** Finds the proxy chosen by the user, an FTP link must never go around it. */
internal class FtpRoutes(
    private val proxyStrategyProvider: ProxyStrategyProvider,
    private val systemProxySelectorProvider: SystemProxySelectorProvider,
    private val autoConfigurableProxyProvider: AutoConfigurableProxyProvider,
) {
    /**
     * @return at least one route, the preferred one first
     * @throws ProxyScriptException
     */
    fun find(link: FtpLink): List<FtpRoute> =
        when (val strategy = proxyStrategyProvider.getProxyStrategyFor(link.publicAddress)) {
            ProxyStrategy.Direct -> listOf(FtpRoute.Direct)
            ProxyStrategy.UseSystem -> select(
                systemProxySelectorProvider.getSystemProxySelector() ?: ProxySelector.getDefault(),
                link,
            )

            is ProxyStrategy.ByScript -> select(
                autoConfigurableProxyProvider.getAutoConfigurableProxy(strategy.scriptPath)
                    ?: throw ProxyScriptException(),
                link,
            )

            is ProxyStrategy.ManualProxy -> listOf(createManualRoute(strategy.proxy))
        }

    private fun select(selector: ProxySelector?, link: FtpLink): List<FtpRoute> =
        selector
            // a file name can contain what a URI refuses, like brackets
            ?.select(URI.create(link.serverAddress))
            ?.map(::FtpRoute)
            ?.ifEmpty { null }
            ?: listOf(FtpRoute.Direct)

    private fun createManualRoute(proxy: com.svdatcore.core.downloader.connection.proxy.Proxy): FtpRoute {
        val address = InetSocketAddress(proxy.host, proxy.port)
        return when (proxy.type) {
            ProxyType.SOCKS -> FtpRoute(Proxy(Proxy.Type.SOCKS, address))
            ProxyType.HTTP -> FtpRoute(
                proxy = Proxy(Proxy.Type.HTTP, address),
                authorization = proxy.username?.let { Credentials.basic(it, proxy.password.orEmpty()) },
            )
        }
    }
}
