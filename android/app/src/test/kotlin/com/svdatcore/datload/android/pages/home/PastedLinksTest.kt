package com.svdatcore.datload.android.pages.home

import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import com.svdatcore.datload.shared.util.extractors.linkextractor.DownloadCredentialExtractor
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.Test

private class FakeLinkExtractor : DownloadCredentialExtractor<String> {
    val receivedTexts = mutableListOf<String>()

    override fun extract(input: String): List<IDownloadCredentials> {
        receivedTexts += input
        return input.lines().filter { it.startsWith("https://") }.map { HttpDownloadCredentials(it) }
    }
}

class PastedLinksTest {
    private val extractor = FakeLinkExtractor()

    private fun linksOf(text: String) = findPastedLinks(text, extractor).map { it.credentials.link }

    @Test
    fun `every link of the pasted text is kept, in order`() {
        linksOf("https://a.example/1\nhttps://b.example/2") shouldContainExactly
                listOf("https://a.example/1", "https://b.example/2")
    }

    @Test
    fun `spaces around the pasted text are ignored`() {
        linksOf("  https://a.example/1 \n") shouldContainExactly listOf("https://a.example/1")
        extractor.receivedTexts shouldContainExactly listOf("https://a.example/1")
    }

    @Test
    fun `a text without link gives nothing`() {
        linksOf("hello").shouldBeEmpty()
    }

    @Test
    fun `an empty text is not even searched`() {
        linksOf("   ").shouldBeEmpty()
        extractor.receivedTexts.shouldBeEmpty()
    }
}
