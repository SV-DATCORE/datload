package com.svdatcore.datload.shared.util

import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.core.downloader.connection.OkHttpHttpDownloaderClient
import com.svdatcore.core.downloader.connection.UserAgentProvider
import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import com.svdatcore.core.downloader.connection.proxy.NoopSystemProxySelectorProvider
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategyProvider
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.InetAddress

/** Every host is this computer, so the tests never use the network. */
fun localDownloaderClient(): HttpDownloaderClient = OkHttpHttpDownloaderClient(
    okHttpClient = OkHttpClient.Builder().dns(Dns { listOf(InetAddress.getLoopbackAddress()) }).build(),
    customUserAgentProvider = object : UserAgentProvider {
        override fun getUserAgent(): String? = null
    },
    proxyStrategyProvider = object : ProxyStrategyProvider {
        override fun getProxyStrategyFor(url: String) = ProxyStrategy.Direct
    },
    systemProxySelectorProvider = NoopSystemProxySelectorProvider(),
    autoConfigurableProxyProvider = AutoConfigurableProxyProvider.NoOp(),
)
