package com.svdatcore.datload.desktop.clipboard

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val isZip: (String) -> Boolean = { it.endsWith(".zip") }

class CopiedLinksTest : FunSpec({
    test("only a text made of links is a request") {
        CopiedLinks.of(" https://a.example/one.zip\nhttps://a.example/two.zip\r\n", isZip) shouldBe
                listOf("https://a.example/one.zip", "https://a.example/two.zip")
        CopiedLinks.of("look at https://a.example/one.zip", isZip) shouldBe emptyList()
        CopiedLinks.of("", isZip) shouldBe emptyList()
    }

    test("a page is not a file") {
        CopiedLinks.of("https://a.example/one.zip https://a.example/page", isZip) shouldBe listOf("https://a.example/one.zip")
        CopiedLinks.of("https://code.example/team/next.js", isZip) shouldBe emptyList()
    }

    test("torrents and FTP files") {
        val magnet = "magnet:?xt=urn:btih:c12fe1c06bba254a9dc9f519b335aa7c1367a88a"
        CopiedLinks.of(magnet, isZip) shouldBe listOf(magnet)
        CopiedLinks.of("https://a.example/linux.torrent", isZip) shouldBe listOf("https://a.example/linux.torrent")
        CopiedLinks.of("ftp://a.example/one.zip", isZip) shouldBe listOf("ftp://a.example/one.zip")
    }
})

private class FakeClipboard : WatchedClipboard {
    @Volatile
    private var content: Pair<Int, String?> = 0 to "https://a.example/before.zip"

    fun copy(text: String?) {
        content = content.first + 1 to text
    }

    override fun version() = content.first
    override fun read() = content.second
}

class ClipboardWatcherTest : FunSpec({
    test("each copy is said once, while it is enabled") {
        val clipboard = FakeClipboard()
        val isEnabled = MutableStateFlow(true)
        val said = Channel<List<String>>(Channel.UNLIMITED)
        val watcher = ClipboardWatcher(isEnabled, clipboard, interval = 20.milliseconds, isWantedFile = isZip)
        val job = watcher.copiedLinks.onEach { said.send(it) }.launchIn(this)
        suspend fun next() = withTimeout(5.seconds) { said.receive() }
        suspend fun nothing() = withTimeoutOrNull(200.milliseconds) { said.receive() } shouldBe null

        nothing()
        clipboard.copy("https://a.example/one.zip")
        next() shouldBe listOf("https://a.example/one.zip")
        nothing()
        // copied again on purpose
        clipboard.copy("https://a.example/one.zip")
        next() shouldBe listOf("https://a.example/one.zip")
        clipboard.copy(null)
        nothing()

        isEnabled.value = false
        delay(100)
        clipboard.copy("https://a.example/two.zip")
        nothing()
        isEnabled.value = true
        nothing()
        job.cancel()
    }
})
