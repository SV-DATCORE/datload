package com.svdatcore.datload.shared.util.extractors.linkextractor

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import kotlin.io.encoding.Base64

private const val REQUEST =
    """{"items":[{"type":"http","link":"https://site.example/a.zip?b=1&c=2"}],"options":{"silentAdd":true,"silentStart":true},"requestId":"r1"}"""

class AddDownloadDeepLinkTest : FunSpec({
    val json = Json { ignoreUnknownKeys = true }
    fun extract(query: String) = AddDownloadDeepLink.extractRequest(json, "${AppDeepLink.scheme}://add?$query")
    fun encode(text: String) = URLEncoder.encode(text, Charsets.UTF_8)

    test("a link opens the window of the download") {
        val request = extract("data=${encode(REQUEST)}").shouldNotBeNull()
        request.items.single().link shouldBe "https://site.example/a.zip?b=1&c=2"
        request.requestId shouldBe "r1"
    }

    test("a link cannot ask for a download without any window, every website can contain one") {
        listOf("data=${encode(REQUEST)}", "b64=true&data=${encode(Base64.encode(REQUEST.toByteArray()))}").forEach {
            val options = extract(it).shouldNotBeNull().options
            options.silentAdd shouldBe false
            options.silentStart shouldBe false
        }
    }

    test("a broken link is ignored") {
        extract("data=nothing").shouldBeNull()
        extract("").shouldBeNull()
    }
})
