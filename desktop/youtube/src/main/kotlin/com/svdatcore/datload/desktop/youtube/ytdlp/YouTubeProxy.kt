package com.svdatcore.datload.desktop.youtube.ytdlp

import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyScriptException
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategyProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyType
import com.svdatcore.core.downloader.connection.proxy.SystemProxySelectorProvider
import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

/**
 * Applies the app's proxy settings to what goes online without the app's own client: yt-dlp, the installation of the
 * tools, and the search for updates. The settings are read at each use, they can change while the app runs.
 */
class YouTubeProxy(
    private val strategyProvider: ProxyStrategyProvider,
    private val systemProvider: SystemProxySelectorProvider,
    private val scriptProvider: AutoConfigurableProxyProvider,
) {
    val selector: ProxySelector = object : ProxySelector() {
        override fun select(uri: URI): List<Proxy> = proxiesFor(uri).ifEmpty { listOf(Proxy.NO_PROXY) }

        override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) {
            selectorOf(strategyFor(uri))?.connectFailed(uri, address, error)
        }
    }

    fun environment(): Map<String, String> {
        return ProxyEnvironment.of(
            strategy = strategyProvider.getProxyStrategyFor(ProxyEnvironment.site.toString()),
            scriptSelector = scriptProvider::getAutoConfigurableProxy,
            systemSelector = systemProvider::getSystemProxySelector,
        )
    }

    fun applyTo(builder: OkHttpClient.Builder): OkHttpClient.Builder {
        return builder.proxySelector(selector).proxyAuthenticator(authenticator).addInterceptor(scriptCheck)
    }

    /** [selector] can't tell this error: when a proxy selector throws, OkHttp asks it again without end. */
    private val scriptCheck = Interceptor { chain ->
        val strategy = strategyFor(chain.request().url.toUri())
        if (strategy is ProxyStrategy.ByScript && selectorOf(strategy) == null) throw ProxyScriptException()
        chain.proceed(chain.request())
    }

    private val authenticator = Authenticator { _, response ->
        val proxy = (strategyFor(response.request.url.toUri()) as? ProxyStrategy.ManualProxy)?.proxy
        val username = proxy?.username?.takeIf { it.isNotEmpty() }
        val wasRefused = response.request.header(PROXY_AUTHORIZATION) != null
        if (username == null || wasRefused) {
            null
        } else {
            val credentials = Credentials.basic(username, proxy.password.orEmpty())
            response.request.newBuilder().header(PROXY_AUTHORIZATION, credentials).build()
        }
    }

    private fun strategyFor(uri: URI) = strategyProvider.getProxyStrategyFor(uri.toString())

    private fun proxiesFor(uri: URI): List<Proxy> {
        return when (val strategy = strategyFor(uri)) {
            is ProxyStrategy.ManualProxy -> listOf(strategy.proxy.toJavaProxy())
            is ProxyStrategy.ByScript -> selectorOf(strategy)?.select(uri) ?: listOf(unknownProxy)
            ProxyStrategy.Direct, ProxyStrategy.UseSystem -> selectorOf(strategy)?.select(uri).orEmpty()
        }
    }

    private fun selectorOf(strategy: ProxyStrategy): ProxySelector? {
        return when (strategy) {
            ProxyStrategy.Direct, is ProxyStrategy.ManualProxy -> null
            ProxyStrategy.UseSystem -> systemProvider.getSystemProxySelector()
            is ProxyStrategy.ByScript -> scriptProvider.getAutoConfigurableProxy(strategy.scriptPath)
        }
    }

    private fun com.svdatcore.core.downloader.connection.proxy.Proxy.toJavaProxy(): Proxy {
        val javaType = when (type) {
            ProxyType.HTTP -> Proxy.Type.HTTP
            ProxyType.SOCKS -> Proxy.Type.SOCKS
        }
        return Proxy(javaType, InetSocketAddress(host, port))
    }

    private companion object {
        const val PROXY_AUTHORIZATION = "Proxy-Authorization"

        // this name can't exist, see RFC 2606
        val unknownProxy = Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("proxy.invalid", 1))
    }
}
