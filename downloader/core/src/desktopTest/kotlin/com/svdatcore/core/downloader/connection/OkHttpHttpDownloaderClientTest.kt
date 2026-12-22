package com.svdatcore.core.downloader.connection

import com.svdatcore.core.downloader.downloaditem.hls.testClient
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Credentials

class OkHttpHttpDownloaderClientTest : FunSpec({
    suspend fun sentAuthorization(username: String?, password: String?): String? {
        val server = MockWebServer().also { it.start() }
        try {
            server.enqueue(MockResponse())
            testClient.head(
                HttpDownloadCredentials(link = server.url("/file").toString(), username = username, password = password),
                start = null,
                end = null,
            )
            return server.takeRequest().headers["Authorization"]
        } finally {
            server.close()
        }
    }

    test("the user name and the password are sent") {
        sentAuthorization("user", "secret") shouldBe Credentials.basic("user", "secret")
    }

    test("a user name without a password is sent too: it can be the token of an API") {
        sentAuthorization("token", null) shouldBe Credentials.basic("token", "")
    }

    test("nothing is sent without a user name") {
        sentAuthorization(null, null) shouldBe null
        sentAuthorization("", "secret") shouldBe null
    }
})
