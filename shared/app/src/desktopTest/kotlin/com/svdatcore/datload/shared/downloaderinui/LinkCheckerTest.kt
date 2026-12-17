package com.svdatcore.datload.shared.downloaderinui

import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.MutableStateFlow

class LinkCheckerTest : FunSpec({
    class CountingLinkChecker(link: HttpDownloadCredentials) :
        LinkChecker<HttpDownloadCredentials, HttpResponseInfo, DownloadSize.Bytes>(link) {
        val asked = mutableListOf<HttpDownloadCredentials>()
        override val suggestedName = MutableStateFlow<String?>(null)
        override val downloadSize = MutableStateFlow<DownloadSize.Bytes?>(null)
        override fun infoUpdated(responseInfo: HttpResponseInfo?) = Unit
        override suspend fun actualCheck(credentials: HttpDownloadCredentials): HttpResponseInfo {
            asked += credentials
            return HttpResponseInfo(statusCode = 200, message = "", requestUrl = credentials.link)
        }
    }

    val link = HttpDownloadCredentials(link = "http://localhost/file.zip")

    test("a link is checked again only when something changed") {
        val checker = CountingLinkChecker(link)
        checker.needsCheck() shouldBe true
        checker.check()
        checker.needsCheck() shouldBe false

        val withPassword = link.copy(username = "user", password = "secret")
        checker.credentials.value = withPassword
        checker.needsCheck() shouldBe true
        checker.check()
        checker.asked shouldContainExactly listOf(link, withPassword)
    }

    test("the user can always ask again") {
        val checker = CountingLinkChecker(link)
        checker.check()
        checker.check()
        checker.asked.size shouldBe 2
    }
})
