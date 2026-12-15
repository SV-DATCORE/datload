package com.svdatcore.datload.updateapplier

import com.svdatcore.datload.updatechecker.UpdateSource
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempfile
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.io.File

// printf 'datload' | sha256sum
private const val CONTENT = "datload"
private const val DIGEST_OF_CONTENT = "sha256:eb522097054c8bb750a908e73750ad810eb0225443f190e7bc54da67b781f3e9"

private class FakeDownloader(private val file: File) : UpdateDownloader() {
    val removed = mutableListOf<String>()

    override suspend fun downloadUpdateFile(updateDirectDownloadLink: UpdateSource.DirectDownloadLink): File = file

    override suspend fun removeUpdateFiles(updateDirectDownloadLink: UpdateSource.DirectDownloadLink) {
        removed += updateDirectDownloadLink.name
    }

    override suspend fun removeAllUpdateFiles() = Unit
}

private fun updateWith(digest: String?) = UpdateSource.DirectDownloadLink(
    link = "https://github.com/SV-DATCORE/datload/releases/download/v1.1.0/Datload_1.1.0_windows_x64.exe",
    name = "Datload_1.1.0_windows_x64.exe",
    hash = digest,
    installableArch = null,
)

class UpdateDownloaderTest : FunSpec({
    fun downloaderOf(content: String) = FakeDownloader(tempfile().apply { writeText(content) })

    test("gives the file that was published") {
        val downloader = downloaderOf(CONTENT)
        downloader.prepareUpdate(updateWith(DIGEST_OF_CONTENT)).isValid() shouldBe true
        downloader.removed.shouldBeEmpty()
    }

    test("accepts a digest in capital letters") {
        downloaderOf(CONTENT).prepareUpdate(updateWith(DIGEST_OF_CONTENT.uppercase())).isValid() shouldBe true
    }

    test("refuses and removes a file that is not the published one") {
        val downloader = downloaderOf("something else")
        shouldThrow<IllegalArgumentException> { downloader.prepareUpdate(updateWith(DIGEST_OF_CONTENT)) }
        downloader.removed shouldContainExactly listOf("Datload_1.1.0_windows_x64.exe")
    }

    listOf(null, "", "md5:0123456789abcdef", "sha256:1234").forEach { digest ->
        test("refuses an update that can't be verified: $digest") {
            shouldThrow<IllegalArgumentException> { downloaderOf(CONTENT).prepareUpdate(updateWith(digest)) }
        }
    }
})
