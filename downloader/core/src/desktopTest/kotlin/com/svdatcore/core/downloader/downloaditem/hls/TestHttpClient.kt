package com.svdatcore.core.downloader.downloaditem.hls

import com.svdatcore.core.downloader.connection.OkHttpHttpDownloaderClient
import com.svdatcore.core.downloader.connection.UserAgentProvider
import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategyProvider
import com.svdatcore.core.downloader.connection.proxy.SystemProxySelectorProvider
import okhttp3.OkHttpClient
import java.net.ProxySelector

internal val testClient = OkHttpHttpDownloaderClient(
    okHttpClient = OkHttpClient(),
    customUserAgentProvider = object : UserAgentProvider {
        override fun getUserAgent(): String? = null
    },
    proxyStrategyProvider = object : ProxyStrategyProvider {
        override fun getProxyStrategyFor(url: String): ProxyStrategy = ProxyStrategy.Direct
    },
    systemProxySelectorProvider = object : SystemProxySelectorProvider {
        override fun getSystemProxySelector(): ProxySelector? = null
    },
    autoConfigurableProxyProvider = object : AutoConfigurableProxyProvider {
        override fun getAutoConfigurableProxy(uri: String): ProxySelector? = null
    },
)
