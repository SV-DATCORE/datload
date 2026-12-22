package com.svdatcore.datload.shared.util.dns

import com.svdatcore.core.util.singleEntryCache
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import okhttp3.internal.OkHttpInternalApi
import okhttp3.internal.platform.Platform
import java.net.InetAddress


@OptIn(OkHttpInternalApi::class)
class AppDns(
    private val parentClient: OkHttpClient,
    private val dnsOptionProvider: DnsOptionProvider,
    private val systemDns: Dns = Platform.get().systemDns,
) : Dns {

    private var lastUsedDns = singleEntryCache<DNSOption, Dns>(
        threadSafe = true,
    )

    fun getDelegate(): Dns {
        return lastUsedDns.getOrCreate(dnsOptionProvider.getDNSOption()) {
            createDnsFromOptions(it)
        }
    }

    private fun createDnsFromOptions(dnsOption: DNSOption): Dns {
        val dns = when (dnsOption) {
            is DNSOption.DnsOverHttps -> DnsOverHttps.Builder()
                .client(parentClient)
                .url(dnsOption.url.toHttpUrl())
                .build()

            DNSOption.System -> systemDns
        }
        return dns
    }

    private fun getDelegateFor(hostname: String): Dns {
        return if (isLocalName(hostname)) systemDns else getDelegate()
    }

    /**
     * Only the system knows the computers of the local network. A server on the internet can't find them, and it has no
     * reason to hear about them.
     */
    private fun isLocalName(hostname: String): Boolean {
        val name = hostname.removeSuffix(".")
        // like "nas" or "localhost"
        return '.' !in name || localSuffixes.any { name.endsWith(it, ignoreCase = true) }
    }

    override fun lookup(hostname: String): List<InetAddress> {
        return getDelegateFor(hostname).lookup(hostname)
    }

    override fun newCall(request: Dns.Request): Dns.Call {
        return getDelegateFor(request.hostname).newCall(request)
    }

    private companion object {
        val localSuffixes = listOf(".local", ".lan", ".home.arpa", ".internal")
    }
}
