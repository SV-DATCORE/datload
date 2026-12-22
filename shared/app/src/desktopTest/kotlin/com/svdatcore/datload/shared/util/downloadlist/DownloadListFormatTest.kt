package com.svdatcore.datload.shared.util.downloadlist

import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadItem
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import java.io.File

class DownloadListFormatTest : FunSpec({
    fun item(link: String, name: String, page: String? = null) = HttpDownloadItem(
        id = 1, folder = "/private/folder", name = name, link = link, downloadPage = page,
        username = "me", password = "secret", headers = mapOf("Cookie" to "session=secret"),
    )

    test("what is written can be read") {
        val text = DownloadListFormat.write(
            listOf(
                item("https://a.example/one.zip?key=1", "été.zip", page = "https://a.example/"),
                item("https://a.example/two.zip", ""),
            )
        )
        DownloadListFormat.read(text) shouldBe listOf(
            ListedDownload("https://a.example/one.zip?key=1", "été.zip", "https://a.example/"),
            ListedDownload("https://a.example/two.zip"),
        )
    }

    test("nothing private is written") {
        val text = DownloadListFormat.write(listOf(item("ftp://me:secret@a.example/one.zip?mail=a@b", "one.zip")))
        text shouldNotContain "secret"
        text shouldNotContain "private"
        DownloadListFormat.read(text).single().link shouldBe "ftp://a.example/one.zip?mail=a@b"
    }

    test("no place on this computer is written") {
        val local = item(File("private/one.torrent").absolutePath, "one")
        val localLink = item(File("private/two.torrent").toURI().toString(), "two")
        val magnet = item("magnet:?xt=urn:btih:${"a".repeat(40)}", "three", page = "file:///C:/Users/private/page.html")
        val web = item("https://a.example/four.torrent", "four")
        listOf(local, localLink, magnet, web).map(DownloadListFormat::canBeWritten) shouldBe listOf(false, false, true, true)

        val text = DownloadListFormat.write(listOf(local, localLink, magnet, web))
        text shouldNotContain "private"
        DownloadListFormat.read(text) shouldBe listOf(
            ListedDownload(magnet.link, "three"),
            ListedDownload(web.link, "four"),
        )
    }

    test("a text with links") {
        DownloadListFormat.read("\uFEFFhttps://a.example/one.zip\r\nhttps://a.example/two.zip\r\nhttps://a.example/one.zip")
            .map { it.link } shouldBe listOf("https://a.example/one.zip", "https://a.example/two.zip")
        DownloadListFormat.read("nothing here") shouldBe emptyList()
        DownloadListFormat.read("{ \"other\": 1 }") shouldBe emptyList()
        DownloadListFormat.read("") shouldBe emptyList()
    }

    test("a list can't make the app connect to another computer") {
        val text = """{ "downloads": [{ "link": "\\\\\\\\evil.example\\\\share\\\\a.torrent" }, { "link": "https://a.example/one.zip" }] }"""
        DownloadListFormat.read(text).map { it.link } shouldBe listOf("https://a.example/one.zip")
    }

    test("a list of Internet Download Manager") {
        val text = "<\r\nhttps://a.example/one.zip\r\nreferer: https://a.example/page\r\nUser-Agent: Mozilla/5.0\r\n>\r\n" +
                "<\r\nhttps://a.example/two.zip\r\n>\r\n"
        DownloadListFormat.read(text) shouldBe listOf(
            ListedDownload("https://a.example/one.zip", page = "https://a.example/page"),
            ListedDownload("https://a.example/two.zip"),
        )
    }
})
