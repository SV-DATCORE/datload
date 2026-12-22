package com.svdatcore.datload.desktop.youtube.ytdlp

import com.svdatcore.core.downloader.connection.proxy.Proxy
import com.svdatcore.core.downloader.connection.proxy.ProxyScriptException
import com.svdatcore.core.downloader.connection.proxy.ProxyStrategy
import com.svdatcore.core.downloader.connection.proxy.ProxyType
import java.net.InetSocketAddress
import java.net.ProxySelector
import java.net.URI
import java.net.URLEncoder

/**
 * The proxy is given to yt-dlp through its environment: a command line can be read by every program of the computer,
 * and a proxy may have a password.
 */
object ProxyEnvironment {
    internal val site = URI("https://www.youtube.com/")

    /** @throws ProxyScriptException */
    fun of(
        strategy: ProxyStrategy,
        scriptSelector: (scriptPath: String) -> ProxySelector?,
        systemSelector: () -> ProxySelector?,
    ): Map<String, String> {
        return when (strategy) {
            ProxyStrategy.Direct -> withoutProxy()
            is ProxyStrategy.ManualProxy -> variables(strategy.proxy.toUrl())
            is ProxyStrategy.ByScript -> fromSelector(scriptSelector(strategy.scriptPath) ?: throw ProxyScriptException())
            // when nothing is known about the system, the variables it may have still apply
            ProxyStrategy.UseSystem -> systemSelector()?.let(::fromSelector).orEmpty()
        }
    }

    /**
     * the servers can only be tested directly when nothing stands in between
     */
    fun hasProxy(environment: Map<String, String>): Boolean = !environment["HTTPS_PROXY"].isNullOrEmpty()

    private fun withoutProxy() = variables(proxy = "", exceptions = "*")

    private fun variables(proxy: String, exceptions: String = ""): Map<String, String> {
        val upperCase = mapOf(
            "HTTP_PROXY" to proxy,
            "HTTPS_PROXY" to proxy,
            "ALL_PROXY" to proxy,
            "NO_PROXY" to exceptions,
        )
        return upperCase + upperCase.mapKeys { (name) -> name.lowercase() }
    }

    private fun fromSelector(selector: ProxySelector): Map<String, String> {
        val proxy = selector.select(site)?.firstOrNull() ?: return withoutProxy()
        val address = proxy.address() as? InetSocketAddress ?: return withoutProxy()
        val scheme = if (proxy.type() == java.net.Proxy.Type.SOCKS) SOCKS else HTTP
        return variables("$scheme://${address.hostString.asUrlHost()}:${address.port}")
    }

    private fun Proxy.toUrl(): String {
        val scheme = when (type) {
            ProxyType.HTTP -> HTTP
            ProxyType.SOCKS -> SOCKS
        }
        val credentials = username?.takeIf { it.isNotEmpty() }
            ?.let { "${it.encoded()}:${password.orEmpty().encoded()}@" }
            .orEmpty()
        return "$scheme://$credentials${host.asUrlHost()}:$port"
    }

    private fun String.asUrlHost() = if (':' in this && !startsWith("[")) "[$this]" else this
    private fun String.encoded() = URLEncoder.encode(this, Charsets.UTF_8).replace("+", "%20")

    private const val HTTP = "http"

    // the "h" lets the proxy resolve the names
    private const val SOCKS = "socks5h"
}
