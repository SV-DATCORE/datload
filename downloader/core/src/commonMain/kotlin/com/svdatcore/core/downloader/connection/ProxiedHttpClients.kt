package com.svdatcore.core.downloader.connection

import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyScriptException
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyType
import com.svdatcore.core.downloader.connection.proxy.SystemProxySelectorProvider
import com.svdatcore.core.util.singleEntryCache
import okhttp3.Credentials
import okhttp3.OkHttpClient
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import com.svdatcore.core.downloader.connection.proxy.Proxy as ManualProxy

/**
 * Gives the client of a proxy.
 *
 * OkHttp only reuses a connection for the same proxy objects: with a new client for each request, every part of a
 * download would pay for a new connection to the proxy, then to the server.
 */
internal class ProxiedHttpClients(
    private val directClient: OkHttpClient,
    private val systemProxySelectorProvider: SystemProxySelectorProvider,
    private val autoConfigurableProxyProvider: AutoConfigurableProxyProvider,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val findAddress: (host: String, port: Int) -> InetSocketAddress = ::InetSocketAddress,
) {
    private data class ManualProxyRoute(val proxy: ManualProxy, val address: InetSocketAddress)

    private val manualProxyClient = singleEntryCache<ManualProxyRoute, OkHttpClient>()
    private val proxySelectorClient = singleEntryCache<ProxySelector, OkHttpClient>()

    /** @throws ProxyScriptException */
    fun getClient(strategy: ProxyStrategy): OkHttpClient = when (strategy) {
        ProxyStrategy.Direct -> directClient
        ProxyStrategy.UseSystem -> getClient(getSystemProxySelector())

        is ProxyStrategy.ByScript -> getClient(
            autoConfigurableProxyProvider.getAutoConfigurableProxy(strategy.scriptPath) ?: throw ProxyScriptException()
        )

        is ProxyStrategy.ManualProxy -> getClient(strategy.proxy)
    }

    /** The address is searched each time: a laptop can move to a network where the one of its proxy changes. */
    private fun getClient(proxy: ManualProxy): OkHttpClient =
        manualProxyClient.getOrCreate(ManualProxyRoute(proxy, findAddress(proxy.host, proxy.port)), ::createClient)

    private class FoundSelector(val selector: ProxySelector?, val foundAt: TimeMark)

    private var lastFound: FoundSelector? = null

    /** Each search gives a new selector, but the parts of a file begin together and must share their connections. */
    @Synchronized
    private fun getSystemProxySelector(): ProxySelector? {
        val found = lastFound?.takeIf { it.foundAt.elapsedNow() < SEARCH_INTERVAL }
            ?: FoundSelector(
                selector = systemProxySelectorProvider.getSystemProxySelector() ?: ProxySelector.getDefault(),
                foundAt = timeSource.markNow(),
            ).also { lastFound = it }
        return found.selector
    }

    private fun getClient(proxySelector: ProxySelector?): OkHttpClient {
        if (proxySelector == null) return directClient
        return proxySelectorClient.getOrCreate(proxySelector) {
            directClient.newBuilder().proxySelector(it).build()
        }
    }

    private fun createClient(route: ManualProxyRoute): OkHttpClient {
        val proxy = route.proxy
        val type = when (proxy.type) {
            ProxyType.HTTP -> Proxy.Type.HTTP
            ProxyType.SOCKS -> Proxy.Type.SOCKS
        }
        // not with a selector: OkHttp does without it, so without the proxy, for the hosts that java.net.URI refuses
        val builder = directClient.newBuilder().proxy(Proxy(type, route.address))
        val username = proxy.username
        if (username != null && proxy.type == ProxyType.HTTP) {
            val credentials = Credentials.basic(username, proxy.password.orEmpty())
            builder.proxyAuthenticator { _, response ->
                // the proxy refuses them: asking again and again could lock the account
                if (response.request.header("Proxy-Authorization") == credentials) return@proxyAuthenticator null
                response.request
                    .newBuilder()
                    .header("Proxy-Authorization", credentials)
                    .build()
            }
        }
        return builder.build()
    }

    private companion object {
        val SEARCH_INTERVAL = 5.seconds
    }
}
