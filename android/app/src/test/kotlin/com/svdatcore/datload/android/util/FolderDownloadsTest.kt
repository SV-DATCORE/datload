package com.svdatcore.datload.android.util

import com.svdatcore.core.util.osfileutil.ExternalStorageDocument
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** A torrent is often a folder, the other downloads never are. */
class FolderDownloadsTest {
    @get:Rule
    val temporary = TemporaryFolder()
    private val phone = File("/storage/emulated/0")

    @Test
    fun `a folder is shown by the files app`() {
        ExternalStorageDocument.idOf(File(phone, "Download/Album"), phone) shouldBe "primary:Download/Album"
        ExternalStorageDocument.idOf(phone, phone) shouldBe "primary:"
        ExternalStorageDocument.idOf(File("/storage/1A2B-3C4D/Films"), phone) shouldBe "1A2B-3C4D:Films"
    }

    @Test
    fun `a private folder is not`() {
        ExternalStorageDocument.idOf(File("/data/data/app/files"), phone) shouldBe null
        ExternalStorageDocument.idOf(File("/storage/emulated/01/Album"), phone) shouldBe null
    }

    @Test
    fun `the files of a folder are shared`() {
        val album = temporary.newFolder("Album")
        val first = album.resolve("one.mp3").apply { writeText("1") }
        val second = album.resolve("cd2").apply { mkdir() }.resolve("two.mp3").apply { writeText("2") }
        shareableFilesOf(album).shouldContainExactlyInAnyOrder(first, second)
        shareableFilesOf(first) shouldBe listOf(first)
        shareableFilesOf(album.resolve("missing")) shouldBe emptyList()
    }

    @Test
    fun `thousands of files are not`() {
        val album = temporary.newFolder("Photos")
        repeat(501) { album.resolve("$it.jpg").createNewFile() }
        shareableFilesOf(album) shouldBe emptyList()
    }
}
