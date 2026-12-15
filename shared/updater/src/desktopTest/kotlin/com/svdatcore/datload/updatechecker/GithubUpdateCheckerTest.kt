package com.svdatcore.datload.updatechecker

import com.svdatcore.datload.github.GithubApi
import io.github.z4kn4fein.semver.Version
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

class GithubUpdateCheckerTest : FunSpec({
    /** GitHub never receives the request, the client answers itself */
    fun checkerWithAnswer(code: Int, body: String = "{}"): GithubUpdateChecker {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_2)
                .code(code)
                .message("")
                .body(body.toResponseBody())
                .build()
        }.build()
        return GithubUpdateChecker(Version.parse("1.0.0"), GithubApi("owner", "repo", client))
    }

    test("a project without release has no update") {
        checkerWithAnswer(404).check() shouldBe null
    }

    test("another refusal is an error that says why") {
        shouldThrow<IllegalStateException> {
            checkerWithAnswer(403).check()
        }.message shouldContain "403"
    }

    test("a release without file for this computer is still an error") {
        shouldThrow<IllegalArgumentException> {
            checkerWithAnswer(200, """{"tag_name":"v2.0.0","assets":[]}""").check()
        }
    }
})
