package com.svdatcore.datload.desktop.youtube.link

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

class YouTubeLinkTest : FunSpec({
    val id = "aqz-KE-bpKQ"

    listOf(
        "https://www.youtube.com/watch?v=$id",
        "http://youtube.com/watch?v=$id",
        "https://m.youtube.com/watch?v=$id&t=42s",
        "https://music.youtube.com/watch?v=$id&si=abc",
        "https://www.youtube.com/watch?list=PL123&v=$id&index=2",
        "https://youtu.be/$id",
        "https://youtu.be/$id?si=tracking",
        "https://www.youtube.com/shorts/$id",
        "https://www.youtube.com/live/$id?feature=share",
        "https://www.youtube.com/embed/$id",
        "https://www.youtube-nocookie.com/embed/$id",
        "https://www.youtube.com/v/$id",
        "  https://youtu.be/$id  ",
    ).forEach { link ->
        test("recognizes <$link>") {
            YouTubeLink.parse(link)?.videoId shouldBe id
        }
    }

    listOf(
        "",
        "not a link",
        "https://www.youtube.com/",
        "https://www.youtube.com/playlist?list=PL123",
        "https://www.youtube.com/@Blender",
        "https://www.youtube.com/watch?v=short",
        "https://www.youtube.com/watch?v=aqz-KE-bpKQextra",
        "https://www.youtube.com/watch?v=aqz-KE-b;KQ",
        "https://example.com/watch?v=$id",
        "https://youtube.com.evil.example/watch?v=$id",
        "https://notyoutube.com/watch?v=$id",
        "ftp://youtube.com/watch?v=$id",
        "https://youtu.be/",
        "https://youtu.be/--exec=calc",
    ).forEach { link ->
        test("rejects <$link>") {
            YouTubeLink.parse(link).shouldBeNull()
        }
    }

    test("builds a canonical link that only carries the video id") {
        YouTubeLink.parse("https://youtu.be/$id?si=tracking&t=3")
            ?.canonicalUrl shouldBe "https://www.youtube.com/watch?v=$id"
    }
})
