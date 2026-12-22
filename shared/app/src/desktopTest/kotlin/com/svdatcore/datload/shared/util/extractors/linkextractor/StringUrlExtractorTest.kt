package com.svdatcore.datload.shared.util.extractors.linkextractor

import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File

private const val MAGNET = "magnet:?xt=urn:btih:dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c&dn=Film"

class StringUrlExtractorTest : FunSpec({
    test("each line may be a link") {
        StringUrlExtractor.extract("https://a.example/1.zip\n\n  $MAGNET \nnot a link") shouldBe
                listOf("https://a.example/1.zip", MAGNET)
    }

    test("the files of an FTP server, not its folders") {
        StringUrlExtractor.extract("ftp://files.example/a.zip") shouldBe listOf("ftp://files.example/a.zip")
        StringUrlExtractor.extract("see ftp://files.example/a.zip and ftp://files.example/folder/") shouldBe
                listOf("ftp://files.example/a.zip")
    }

    test("finds the links inside a text") {
        StringUrlExtractor.extract("the film ($MAGNET and the music: https://a.example/song.mp3.") shouldBe
                listOf(MAGNET, "https://a.example/song.mp3")
    }

    test("the trackers of a magnet link are not downloads") {
        val magnet = "$MAGNET&tr=https://tracker.example/announce"
        StringUrlExtractor.extract("see $magnet") shouldBe listOf(magnet)
        StringUrlExtractor.extract(magnet) shouldBe listOf(magnet)
    }

    test("ignores a magnet link that is not a torrent") {
        StringUrlExtractor.extract("magnet:?xt=urn:btih:1234") shouldBe emptyList()
    }

    test("recognizes the path of a .torrent file, as Windows copies it") {
        val path = File("a folder/ubuntu.torrent").absolutePath
        StringUrlExtractor.extract(path) shouldBe listOf(path)
        StringUrlExtractor.extract("\"$path\"") shouldBe listOf(path)
        StringUrlExtractor.extract(File("video.mp4").absolutePath) shouldBe emptyList()
    }

    test("a text can't make the app connect to another computer") {
        if (Platform.isWindows()) {
            StringUrlExtractor.extract("""\\server\share\a.torrent""") shouldBe emptyList()
            StringUrlExtractor.extract("//server/share/a.torrent") shouldBe emptyList()
        }
        StringUrlExtractor.extract("file://server/share/a.torrent") shouldBe emptyList()
    }
})
