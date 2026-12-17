package com.svdatcore.datload.shared.torrent

import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.core.downloader.connection.OkHttpHttpDownloaderClient
import com.svdatcore.core.downloader.connection.UserAgentProvider
import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategyProvider
import com.svdatcore.core.downloader.connection.proxy.SystemProxySelectorProvider
import java.net.ProxySelector
import okhttp3.OkHttpClient

fun testWebClient(): HttpDownloaderClient = OkHttpHttpDownloaderClient(
    okHttpClient = OkHttpClient(),
    customUserAgentProvider = object : UserAgentProvider {
        override fun getUserAgent(): String? = null
    },
    proxyStrategyProvider = strategyOf(ProxyStrategy.Direct),
    systemProxySelectorProvider = systemProxy(null),
    autoConfigurableProxyProvider = AutoConfigurableProxyProvider.NoOp(),
)

fun strategyOf(strategy: ProxyStrategy) = object : ProxyStrategyProvider {
    override fun getProxyStrategyFor(url: String): ProxyStrategy = strategy
}

fun systemProxy(selector: ProxySelector?) = object : SystemProxySelectorProvider {
    override fun getSystemProxySelector(): ProxySelector? = selector
}
