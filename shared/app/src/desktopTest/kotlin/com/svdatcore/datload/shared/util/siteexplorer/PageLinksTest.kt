package com.svdatcore.datload.shared.util.siteexplorer

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

class PageLinksTest : FunSpec({
    fun linksOf(html: String, address: String = "https://site.example/docs/") = PageLinks.of(html.toByteArray(), address)
    fun filesOf(html: String) = linksOf(html).filter { it.isFile }.map { it.address }
    fun pagesOf(html: String) = linksOf(html).filterNot { it.isFile }.map { it.address }

    test("links are read as a browser would, whatever their form") {
        val html = """
            <base href="https://site.example/files/">
            <A HREF='book one.pdf'>1</A> <a href=/root.zip>2</a> <a href="//cdn.example/a.mp3?x=1&amp;y=2">3</a>
            <a href="next">4</a> <a href="page.php?id=1">5</a> <a href="mailto:a@b.example">6</a> <!-- <a href="no.zip"> -->
        """
        filesOf(html) shouldContainExactlyInAnyOrder listOf(
            "https://site.example/files/book%20one.pdf",
            "https://site.example/root.zip",
            "https://cdn.example/a.mp3?x=1&y=2",
        )
        pagesOf(html).filter { it.startsWith("http") } shouldContainExactlyInAnyOrder listOf(
            "https://site.example/files/next",
            "https://site.example/files/page.php?id=1",
        )
    }

    test("pictures, videos and sounds are files, in their biggest size") {
        val html = """
            <img src="small" srcset="m.jpg 480w, l.jpg 1200w, s.jpg 200w"> <img data-src="lazy.webp">
            <video poster="p.png"><source src="v.m3u8"></video> <audio src="a.ogg"></audio>
            <meta property="og:image" content="/og.jpg"> <img src="data:image/png;base64,AAAA">
        """
        filesOf(html).filter { it.startsWith("https:") } shouldContainExactlyInAnyOrder listOf(
            "small", "l.jpg", "lazy.webp", "p.png", "v.m3u8", "a.ogg",
        ).map { "https://site.example/docs/$it" } + "https://site.example/og.jpg"
    }

    test("a link to download, a magnet and a file on FTP are files") {
        val magnet = "magnet:?xt=urn:btih:c12fe1c06bba254a9dc9f519b335aa7c1367a88a&dn=x"
        filesOf("""<a href="get" download>1</a> <a href="$magnet">2</a> <a href="ftp://f.example/a.iso">3</a>""") shouldBe
            listOf("https://site.example/docs/get", magnet, "ftp://f.example/a.iso")
    }

    test("a page without any link gives nothing") {
        linksOf("").shouldBeEmpty()
        linksOf("not a page \u0000").shouldBeEmpty()
    }

    test("an address says if it leads to a file") {
        listOf("https://a.example/x.7z", "https://a.example/a.b/x.mp4?t=1#z").forEach { FileAddress.isFile(it) shouldBe true }
        listOf(
            "https://site.zip", "https://a.example/", "https://a.example/v1.2", "https://a.example/a.zip/", "",
            "https://a.example/index.php", "https://a.example/get?file=a.zip",
        ).forEach { FileAddress.isFile(it) shouldBe false }
    }
})

class SiteAddressTest : FunSpec({
    test("the pages of other sites are not followed") {
        val site = SiteAddress.parse("www.site.example/docs/a.html").shouldNotBeNull()
        site.start.toString() shouldBe "https://www.site.example/docs/a.html"
        site.pageOf("https://site.example/x#part").toString() shouldBe "https://site.example/x"
        site.pageOf("http://files.site.example/x").shouldNotBeNull()
        site.pageOf("https://othersite.example/x").shouldBeNull()
        site.pageOf("https://site.example.evil.test/x").shouldBeNull()
        site.pageOf("file:///C:/x").shouldBeNull()
    }

    test("the exploration can stay in a folder") {
        val site = SiteAddress.parse("https://site.example/docs/a.html", isFolderOnly = true).shouldNotBeNull()
        site.pageOf("https://site.example/docs/deep/b").shouldNotBeNull()
        site.pageOf("https://site.example/").shouldBeNull()
        site.pageOf("https://site.example/docs2/").shouldBeNull()
    }

    test("what is not an address is refused") {
        listOf("", "   ", "ftp://a.example/", "javascript://x", "a b").forEach { SiteAddress.parse(it).shouldBeNull() }
    }
})

class RefererTest : FunSpec({
    test("another site only learns the name of the site") {
        refererFor("https://a.example/f.zip", "https://a.example/p?q=1#z") shouldBe "https://a.example/p?q=1"
        refererFor("https://cdn.example/f.zip", "https://a.example/p?q=1") shouldBe "https://a.example/"
        refererFor("http://a.example/f.zip", "https://a.example/p").shouldBeNull()
        refererFor("https://a.example/f.zip", "https://me:secret@a.example/p") shouldBe "https://a.example/p"
        refererFor("magnet:?xt=urn:btih:00", "https://a.example/p").shouldBeNull()
    }
})
