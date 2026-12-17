package com.svdatcore.core.downloader.connection.response

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class HttpResponseInfoTest : FunSpec({
    fun response(code: Int, vararg headers: Pair<String, String>) =
        HttpResponseInfo(code, "", "http://localhost/file", responseHeaders = mapOf(*headers))

    test("a partial answer without its own length can still be shared between connections") {
        val response = response(206, "content-range" to "bytes 0-255/1000")
        response.totalLength shouldBe 1000
        response.resumeSupport shouldBe true
    }

    test("a partial answer gives the size of the whole file") {
        val response = response(206, "content-range" to "bytes 0-255/1000", "content-length" to "256")
        response.totalLength shouldBe 1000
        response.resumeSupport shouldBe true
    }

    test("without a usable range, there is no resume") {
        response(206, "content-length" to "256").resumeSupport shouldBe false
        response(206, "content-range" to "bytes 0-255/*", "content-length" to "256").resumeSupport shouldBe false
        response(206, "content-range" to "bytes */1000").resumeSupport shouldBe false
        response(200, "content-length" to "1000").run {
            resumeSupport shouldBe false
            totalLength shouldBe 1000
        }
    }
})
