package com.svdatcore.datload.desktop.utils.proxy

import com.github.markusbernhardt.proxy.selector.misc.BufferedProxySelector
import com.github.markusbernhardt.proxy.selector.misc.ProxyListFallbackSelector
import com.github.markusbernhardt.proxy.selector.pac.PacProxySelector
import com.github.markusbernhardt.proxy.selector.pac.PacScriptSource
import com.github.markusbernhardt.proxy.selector.pac.UrlPacScriptSource
import com.svdatcore.core.downloader.connection.proxy.AutoConfigurableProxyProvider
import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import kotlin.time.TimeSource

class AutoConfigurableProxyProviderForDesktop(
    private val proxyCachingConfig: ProxyCachingConfig
) : AutoConfigurableProxyProvider {
    /** @param selector null when the script could not be read */
    private class Attempt(
        val uri: String,
        val selector: ProxySelector?,
        val endedAt: TimeSource.Monotonic.ValueTimeMark,
    )

    @Volatile
    private var lastAttempt: Attempt? = null

    /** @return null when the script can't be read, the next request tries again */
    override fun getAutoConfigurableProxy(uri: String): ProxySelector? {
        lastAttempt?.takeIf { it.uri == uri }?.selector?.let { return it }
        val askedAt = TimeSource.Monotonic.markNow()
        synchronized(this) {
            // a request which has waited for a failed attempt does not wait for the same timeouts again
            lastAttempt?.takeIf { it.uri == uri && (it.selector != null || it.endedAt > askedAt) }
                ?.let { return it.selector }
            val script = LastReadScript(uri).takeIf { it.isScriptValid() }
            val selector = script?.let { installBufferingAndFallbackBehaviour(PacProxySelector(it)) }
            lastAttempt = Attempt(uri, selector, TimeSource.Monotonic.markNow())
            return selector
        }
    }

    private fun installBufferingAndFallbackBehaviour(selector: PacProxySelector): ProxySelector {
        val buffered = if (proxyCachingConfig.pacCacheSize > 0) {
            BufferedProxySelector(
                proxyCachingConfig.pacCacheSize,
                proxyCachingConfig.pacCacheTTL,
                selector,
                proxyCachingConfig.pacCacheScope
            )
        } else {
            selector
        }
        return ScriptSelector(buffered)
    }

    /**
     * The library connects directly as soon as no proxy answers, here it is only done if the script says so.
     *
     * It also does it for every request which comes while a script is being read: that's why they wait for each other.
     */
    private inner class ScriptSelector(private val script: ProxySelector) : ProxySelector() {
        private val withoutFailedProxies = ProxyListFallbackSelector(script)

        override fun select(uri: URI): List<Proxy> = synchronized(this@AutoConfigurableProxyProviderForDesktop) {
            val chosen = script.select(uri)
            withoutFailedProxies.select(uri).filter { it in chosen }.ifEmpty { chosen }
        }

        override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) {
            withoutFailedProxies.connectFailed(uri, address, error)
        }
    }

    /**
     * The library reads a script again when it has expired. If this fails, it never tries again and connects directly:
     * here the last script which could be read is still used.
     */
    private class LastReadScript(private val uri: String) : PacScriptSource {
        private var source = UrlPacScriptSource(uri)
        private var lastScript: String? = null

        override fun getScriptContent(): String {
            val script = readScript()
            if (script == null) {
                source = UrlPacScriptSource(uri)
            } else {
                lastScript = script
            }
            return lastScript ?: throw IOException("Can't read the script of the proxy")
        }

        private fun readScript(): String? = try {
            // the page of a network which asks to sign in is not a script
            source.scriptContent.takeIf { SCRIPT_FUNCTION in it }
        } catch (_: IOException) {
            // the library has already logged it
            null
        }

        override fun isScriptValid(): Boolean = try {
            getScriptContent()
            true
        } catch (_: IOException) {
            false
        }
    }

    private companion object {
        const val SCRIPT_FUNCTION = "FindProxyForURL"
    }
}
