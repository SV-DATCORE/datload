package com.svdatcore.datload.shared.util.dns

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.CopyOnWriteArrayList

/** Nothing goes out to the network: both servers only remember what they were asked. */
private class DnsServers(option: DNSOption) {
    val address: InetAddress = InetAddress.getByAddress(byteArrayOf(10, 0, 0, 9))
    val askedToSystem = CopyOnWriteArrayList<String>()
    val askedToSecureServer = CopyOnWriteArrayList<String>()
    private val system = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            askedToSystem += hostname
            return listOf(address)
        }

        override fun newCall(request: Dns.Request): Dns.Call {
            askedToSystem += request.hostname
            return super.newCall(request)
        }
    }
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        askedToSecureServer += chain.request().url.host
        throw IOException("the secure server does not answer")
    }.build()
    val dns = AppDns(
        client,
        object : DnsOptionProvider {
            override fun getDNSOption(): DNSOption = option
        },
        system,
    )
}

class AppDnsTest : FunSpec({
    val secure = DNSOption.DnsOverHttps("https://dns.example/dns-query")

    test("the names of the local network are asked to the system, even with secure DNS") {
        val names = listOf(
            "nas", "NAS", "nas.", "localhost", "nas.local", "Printer.Local", "router.lan", "tv.home.arpa",
            "host.docker.internal", "nas.local.",
        )
        val servers = DnsServers(secure)
        names.forEach { servers.dns.lookup(it) shouldBe listOf(servers.address) }
        names.forEach { servers.dns.newCall(Dns.Request(it)) }
        servers.askedToSystem shouldContainExactly names + names.map { it.lowercase() }
        servers.askedToSecureServer.shouldBeEmpty()
    }

    test("the system never hears about the other names, even when the secure server does not answer") {
        val servers = DnsServers(secure)
        listOf("example.com", "example.com.", "nas.local.example.com", "mylan.com", "not-local.org", "xlan.net").forEach {
            servers.askedToSecureServer.clear()
            shouldThrow<IOException> { servers.dns.lookup(it) }
            servers.askedToSecureServer.shouldNotBeEmpty()
            servers.dns.newCall(Dns.Request(it))
        }
        servers.askedToSystem.shouldBeEmpty()
    }

    test("without secure DNS, everything is asked to the system") {
        val servers = DnsServers(DNSOption.System)
        listOf("example.com", "nas").forEach { servers.dns.lookup(it) shouldBe listOf(servers.address) }
        servers.askedToSystem shouldContainExactly listOf("example.com", "nas")
        servers.askedToSecureServer.shouldBeEmpty()
    }
})
