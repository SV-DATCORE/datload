package com.svdatcore.core.downloader.downloaditem.hls

import com.svdatcore.core.util.HttpUrlUtils
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

class PlaylistResourceCredentialsTest : FunSpec({
    val playlist = HLSDownloadCredentials(
        link = "https://video.example/film/index.m3u8",
        headers = mapOf(
            "Accept-Language" to "fr-FR",
            "Authorization" to "Bearer secret",
            "Cookie" to "session=secret",
            "Origin" to "https://site.example",
            "Referer" to "https://site.example/film",
            "Sec-Fetch-Mode" to "cors",
            "User-Agent" to "Browser/1.0",
            "X-Api-Key" to "secret",
        ),
        username = "user",
        password = "secret",
        downloadPage = "https://site.example/film",
        userAgent = "Custom/2.0",
    )

    fun credentialsFor(link: String) = playlist.forPlaylistResource(HttpUrlUtils.createURL(link))

    test("a resource of the same server gets everything the playlist got") {
        val credentials = credentialsFor("https://video.example/film/part0.ts")

        credentials.link shouldBe "https://video.example/film/part0.ts"
        credentials.headers shouldBe playlist.headers
        credentials.username shouldBe "user"
        credentials.password shouldBe "secret"
        credentials.userAgent shouldBe "Custom/2.0"
        credentials.downloadPage shouldBe "https://site.example/film"
    }

    context("another server never gets what identifies the user") {
        withData(
            "https://cdn.example/film/part0.ts",
            "https://video.example.evil.test/part0.ts",
            "https://video.example:8443/film/part0.ts",
            "http://video.example/film/part0.ts",
        ) { link ->
            val credentials = credentialsFor(link)

            credentials.link shouldBe link
            credentials.headers shouldBe mapOf(
                "Accept-Language" to "fr-FR",
                "Origin" to "https://site.example",
                "Referer" to "https://site.example/film",
                "Sec-Fetch-Mode" to "cors",
                "User-Agent" to "Browser/1.0",
            )
            credentials.username.shouldBeNull()
            credentials.password.shouldBeNull()
            credentials.userAgent shouldBe "Custom/2.0"
        }
    }

    test("a playlist without headers stays without headers") {
        HLSDownloadCredentials(link = "https://video.example/index.m3u8")
            .forPlaylistResource(HttpUrlUtils.createURL("https://cdn.example/part0.ts"))
            .headers.shouldBeNull()
    }
})
