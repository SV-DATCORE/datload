package com.svdatcore.datload.shared.torrent.metadata

import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadataBuilder.RawFile
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class TorrentMetadataBuilderTest : FunSpec({
    test("a torrent with one file has no folder") {
        TorrentMetadataBuilder.build("hash", "ubuntu.iso", listOf(RawFile("ubuntu.iso", 10))) shouldBe
                TorrentMetadata("hash", "ubuntu.iso", isFolder = false, listOf(TorrentFile(0, "ubuntu.iso", 10)))
    }

    test("the files are inside the folder of the torrent, the padding is left out but still counted") {
        val metadata = TorrentMetadataBuilder.build(
            "hash", "Album: live",
            listOf(
                RawFile("Album: live/1.mp3", 5),
                RawFile("Album: live/.pad/11", 11, isPadding = true),
                RawFile("Album: live\\covers\\a?.jpg", 7),
            ),
        )
        metadata.name shouldBe "Album live"
        metadata.isFolder shouldBe true
        metadata.files shouldBe listOf(TorrentFile(0, "1.mp3", 5), TorrentFile(2, "covers/a.jpg", 7))
    }

    test("one file in a folder keeps its folder") {
        val metadata = TorrentMetadataBuilder.build("hash", "Root", listOf(RawFile("Root/a/b.txt", 1)))
        metadata.isFolder shouldBe true
        metadata.files.single().path shouldBe "a/b.txt"
    }

    test("the size only counts the files that were chosen") {
        val metadata = TorrentMetadataBuilder.build(
            "hash", "R", listOf(RawFile("R/a", 1), RawFile("R/b", 20), RawFile("R/c", 300)),
        )
        metadata.sizeOf(null) shouldBe 321
        metadata.sizeOf(listOf(0, 2)) shouldBe 301
        metadata.sizeOf(emptyList()) shouldBe 0
        metadata.sizeOf(listOf(7)) shouldBe 0
    }
})
