package com.svdatcore.core.downloader.connection

import com.svdatcore.core.util.HttpUrlUtils
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

private data class Redirection(val from: String, val to: String, val keepsCookies: Boolean)

class CrossSiteCookieInterceptorTest : FunSpec({
    context("cookies only follow a redirection inside the same website") {
        withData(
            Redirection("https://site.example/a", "https://site.example/b", true),
            Redirection("https://www.site.com/a", "https://cdn.site.com/a", true),
            Redirection("http://site.com/a", "https://site.com/a", true),
            Redirection("http://127.0.0.1:8080/a", "http://127.0.0.1:9090/a", true),
            Redirection("https://site.com/a", "http://site.com/a", false),
            Redirection("https://site.com/a", "https://site.com.evil.net/a", false),
            Redirection("https://site.com/a", "https://other.com/a", false),
            Redirection("https://one.github.io/a", "https://two.github.io/a", false),
            Redirection("http://192.168.1.10/a", "http://192.168.1.11/a", false),
        ) { (from, to, keepsCookies) ->
            canReceiveCookiesOf(HttpUrlUtils.createURL(to), HttpUrlUtils.createURL(from)) shouldBe keepsCookies
        }
    }

    context("another website only knows the name of the site of the page") {
        fun refererFor(target: String, referer: String) =
            refererAfterRedirect(referer, HttpUrlUtils.createURL(target), HttpUrlUtils.createURL("https://site.com/a"))

        test("the address of the page is not given") {
            refererFor("https://other.com/a", "https://site.com/list?session=abc") shouldBe "https://site.com/"
        }
        test("nothing is said without encryption") {
            refererFor("http://other.com/a", "https://site.com/list?session=abc").shouldBeNull()
        }
        test("the referer that a server asks for is kept") {
            refererFor("https://cdn.net/a", "https://player.net/embed/1") shouldBe "https://player.net/embed/1"
        }
    }
})
