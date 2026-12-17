package com.svdatcore.core.downloader.connection.proxy

import java.net.ProxySelector

interface AutoConfigurableProxyProvider {
    fun getAutoConfigurableProxy(
        uri: String
    ): ProxySelector?

    class NoOp : AutoConfigurableProxyProvider {
        override fun getAutoConfigurableProxy(uri: String): ProxySelector? {
            return null
        }
    }
}
