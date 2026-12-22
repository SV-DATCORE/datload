package com.svdatcore.datload.shared.util.siteexplorer

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.ByteArrayInputStream

/** @property isFile false when it may be another page */
data class PageLink(val address: String, val isFile: Boolean)

/** Everything that a page links to or shows. */
object PageLinks {
    fun of(html: ByteArray, address: String, charset: String? = null): List<PageLink> {
        val document = Jsoup.parse(ByteArrayInputStream(html), charset, address)
        return (linksOf(document) + mediaOf(document) + previewsOf(document))
            .filter { it.address.isNotBlank() }
            // a page can contain an address with spaces, a request can not
            .map { it.copy(address = it.address.toHttpUrlOrNull()?.toString() ?: it.address) }
            .distinctBy { it.address }
            .toList()
    }

    private fun linksOf(document: Document): Sequence<PageLink> {
        val anchors = document.select("a[href], area[href]").asSequence().map {
            val address = it.absUrl("href").ifEmpty { it.attr("href").trim().takeIf(::isMagnet).orEmpty() }
            PageLink(address, isFile = it.hasAttr("download") || isMagnet(address) || FileAddress.isFile(address))
        }
        val frames = document.select("iframe[src], frame[src]").asSequence().map {
            val address = it.absUrl("src")
            PageLink(address, isFile = FileAddress.isFile(address))
        }
        return anchors + frames
    }

    private fun mediaOf(document: Document): Sequence<PageLink> {
        return document.select("img, source, video, audio, embed, object, track").asSequence()
            .flatMap { element ->
                val simple = MEDIA_ATTRIBUTES.map(element::absUrl)
                simple + SET_ATTRIBUTES.mapNotNull { element.largestOf(it) }
            }
            .map { PageLink(it, isFile = true) }
    }

    /** what the page gives to the social networks, often its best picture or its video */
    private fun previewsOf(document: Document): Sequence<PageLink> {
        return document.select("meta[property=og:image], meta[property=og:video], meta[property=og:audio]").asSequence()
            .map { it.absUrl("content") }
            .filter(FileAddress::isFile)
            .map { PageLink(it, isFile = true) }
    }

    /** The biggest picture of a list such as `small.jpg 480w, big.jpg 1200w`. */
    private fun Element.largestOf(attribute: String): String? {
        val largest = attr(attribute).split(SET_SEPARATOR)
            .map { it.trim().split(SPACES) }
            .filter { it.first().isNotEmpty() }
            .maxByOrNull { it.getOrNull(1)?.dropLast(1)?.toDoubleOrNull() ?: 0.0 }
            ?: return null
        return baseUri().toHttpUrlOrNull()?.resolve(largest.first())?.toString()
    }

    private fun isMagnet(address: String) = address.startsWith("magnet:?", ignoreCase = true)

    // many sites only load a picture when it is seen, its address waits in another attribute
    private val MEDIA_ATTRIBUTES = listOf("src", "data-src", "data-original", "data-lazy-src", "poster", "data")
    private val SET_ATTRIBUTES = listOf("srcset", "data-srcset")
    private val SET_SEPARATOR = Regex(",\\s+")
    private val SPACES = Regex("\\s+")
}

/** What the end of an address says of its content. */
object FileAddress {
    fun isFile(address: String): Boolean = extensionOf(address) != null

    /** @return null for a page, or when the address does not say it */
    private fun extensionOf(address: String): String? {
        val path = address.substringBefore('#').substringBefore('?').substringAfter("://")
        val name = path.substringAfter('/', "").substringAfterLast('/')
        val extension = name.substringAfterLast('.', "").lowercase()
        return extension.takeIf { it.matches(EXTENSION) && it.any(Char::isLetter) && it !in PAGES }
    }

    private val EXTENSION = Regex("[a-z0-9]{1,10}")
    private val PAGES = setOf(
        "html", "htm", "xhtml", "shtml", "mhtml", "php", "php3", "php4", "php5", "phtml", "asp", "aspx", "ashx",
        "jsp", "jspx", "do", "action", "cgi", "pl", "cfm", "py", "rb",
    )
}
