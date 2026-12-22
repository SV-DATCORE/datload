package com.svdatcore.core.util

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

class FtpLinkTest : FunSpec({
    fun parse(link: String) = FtpLink.parse(link).shouldNotBeNull()

    test("an ordinary link uses the usual port and no account") {
        val link = parse("ftp://files.example/pub/linux/image.iso")
        link.host shouldBe "files.example"
        link.port shouldBe 21
        link.username.shouldBeNull()
        link.password.shouldBeNull()
        link.path shouldBe "pub/linux/image.iso"
        link.fileName shouldBe "image.iso"
    }

    test("the account and the port of the link are kept") {
        val link = parse("FTP://jo%40home:p%3Ass@files.example:2121/a.zip")
        link.username shouldBe "jo@home"
        link.password shouldBe "p:ss"
        link.port shouldBe 2121
    }

    test("a port can be the one of http") {
        parse("ftp://files.example:80/a.zip").port shouldBe 80
        parse("ftp://[::1]/a.zip").port shouldBe 21
        parse("ftp://[::1]:2121/a.zip").port shouldBe 2121
    }

    test("special characters of a name are decoded") {
        parse("ftp://files.example/mes%20t%C3%A9l%C3%A9chargements/quoi ?.txt").path shouldBe
                "mes téléchargements/quoi ?.txt"
    }

    test("a path can start at the root of the server") {
        parse("ftp://files.example/%2Fsrv/a.zip").path shouldBe "/srv/a.zip"
    }

    test("the transfer type is not a part of the name") {
        parse("ftp://files.example/a.zip;type=i").path shouldBe "a.zip"
    }

    test("a folder is not a file") {
        FtpLink.parse("ftp://files.example").shouldBeNull()
        FtpLink.parse("ftp://files.example/").shouldBeNull()
        FtpLink.parse("ftp://files.example/pub/").shouldBeNull()
    }

    test("other links are refused") {
        FtpLink.parse("http://files.example/a.zip").shouldBeNull()
        FtpLink.parse("ftps://files.example/a.zip").shouldBeNull()
        FtpLink.parse("ftp://").shouldBeNull()
        FtpLink.parse("").shouldBeNull()
    }

    test("a link can't add commands") {
        FtpLink.parse("ftp://files.example/a.zip%0D%0ADELE%20b.zip").shouldBeNull()
        FtpLink.parse("ftp://jo%0D%0ADELE%20b:x@files.example/a.zip").shouldBeNull()
        FtpLink.parse("ftp://jo:x%0Ay@files.example/a.zip").shouldBeNull()
    }

    test("the public address hides the account") {
        parse("ftp://jo:secret@files.example:2121/pub/a%20b.zip").publicAddress shouldBe
                "ftp://files.example:2121/pub/a%20b.zip"
        parse("ftp://jo:secret@files.example/%2Fsrv/a.zip").publicAddress.let { address ->
            parse(address).path shouldBe "/srv/a.zip"
        }
        parse("ftp://files.example:80/quoi%3F.txt").publicAddress shouldBe "ftp://files.example:80/quoi%3F.txt"
        parse("ftp://[::1]/a.zip").publicAddress shouldBe "ftp://[::1]/a.zip"
    }

    test("the address of the server can always be given to the system") {
        parse("ftp://jo:secret@files.example:2121/Film [1080p].mkv").serverAddress shouldBe "ftp://files.example:2121/"
        parse("ftp://[::1]/a.zip").serverAddress shouldBe "ftp://[::1]/"
    }

    test("tells a name from an address") {
        listOf("ftp://192.168.1.10/a.zip", "ftp://[::1]/a.zip").all { parse(it).isIpAddress } shouldBe true
        listOf("ftp://files.example/a.zip", "ftp://1.files.example/a.zip", "ftp://nas/a.zip")
            .none { parse(it).isIpAddress } shouldBe true
    }

    test("the links of a file are the ones of http and ftp") {
        DownloadLinkUtils.isValidLink("ftp://files.example/a.zip") shouldBe true
        DownloadLinkUtils.isValidLink("https://files.example/") shouldBe true
        DownloadLinkUtils.isValidLink("ftp://files.example/") shouldBe false
        DownloadLinkUtils.isValidLink("file:///C:/a.zip") shouldBe false
        DownloadLinkUtils.extractNameFromLink("ftp://files.example/pub/a%20b.zip") shouldBe "a b.zip"
        DownloadLinkUtils.extractNameFromLink("https://files.example/pub/c.zip") shouldBe "c.zip"
        DownloadLinkUtils.getHost("ftp://files.example/a.zip") shouldBe "files.example"
        DownloadLinkUtils.getHost("https://files.example/a.zip") shouldBe "files.example"
    }
})
