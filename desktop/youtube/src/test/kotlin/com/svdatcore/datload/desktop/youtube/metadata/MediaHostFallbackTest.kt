package com.svdatcore.datload.desktop.youtube.metadata

import com.svdatcore.datload.desktop.youtube.bigBuckBunnyJson
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

class MediaHostFallbackTest : FunSpec({
    val primary = "rr2---sn-aaaa.googlevideo.com"
    val backup = "rr4---sn-bbbb.googlevideo.com"

    fun fallback(vararg reachable: String, probed: MutableList<String> = mutableListOf()) =
        MediaHostFallback { host ->
            probed += host
            host in reachable
        }

    test("nothing changes when the usual server answers") {
        val json = bigBuckBunnyJson()
        fallback(primary, backup).apply(json) shouldBe json
    }

    test("moves every stream to the server YouTube announces as a backup") {
        val result = fallback(backup).apply(bigBuckBunnyJson())
        result shouldNotContain primary
        result shouldContain "https://$backup/videoplayback?mn=sn-aaaa%2Csn-bbbb&fvip=4&itag=299"
        YouTubeVideoInfoParser.parse(result).streams.size shouldBe
                YouTubeVideoInfoParser.parse(bigBuckBunnyJson()).streams.size
    }

    test("leaves the addresses alone when no server answers") {
        val json = bigBuckBunnyJson()
        fallback().apply(json) shouldBe json
    }

    test("asks each server only once") {
        val probed = mutableListOf<String>()
        fallback(backup, probed = probed).apply(bigBuckBunnyJson())
        probed shouldContainExactly listOf(primary, backup)
    }

    test("never follows a server outside googlevideo.com") {
        val json = """{"formats":[{"url":"https://rr1---sn-a.googlevideo.com/videoplayback?mn=sn-a,evil.example/&fvip=1"}]}"""
        fallback("rr1---evil.example/.googlevideo.com").apply(json) shouldBe json
        val foreign = """{"formats":[{"url":"https://example.com/videoplayback?mn=sn-a,sn-b&fvip=1"}]}"""
        fallback("rr1---sn-b.googlevideo.com").apply(foreign) shouldBe foreign
    }
})
