package com.svdatcore.datload.android.pages.add

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.net.toUri
import com.svdatcore.core.util.torrent.TorrentLink
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboCursor

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class ReceivedTorrentFilesTest {
    private val context: Application get() = RuntimeEnvironment.getApplication()
    private val uri: Uri = "content://files/1".toUri()
    private val folder get() = File(context.cacheDir, "received-torrents")

    private fun receive(uri: Uri = this.uri): File? = runBlocking { ReceivedTorrentFiles(context).receive(uri) }

    private fun offer(content: ByteArray, name: String? = null) {
        val resolver = shadowOf(context.contentResolver)
        resolver.registerInputStream(uri, content.inputStream())
        if (name != null) {
            val cursor = RoboCursor()
            cursor.setColumnNames(listOf(OpenableColumns.DISPLAY_NAME))
            cursor.setResults(arrayOf(arrayOf<Any>(name)))
            resolver.setCursor(uri, cursor)
        }
    }

    @Test
    fun `a file opened with the app is copied with its name`() {
        offer(byteArrayOf(1, 2, 3), name = "My film.torrent")

        val copy = receive()!!

        copy.name shouldBe "My film.torrent"
        copy.readBytes().toList() shouldBe listOf<Byte>(1, 2, 3)
        TorrentLink.parse(copy.path).shouldBeInstanceOf<TorrentLink.LocalFile>()
    }

    @Test
    fun `the name given by the other app stays in the folder`() {
        offer(byteArrayOf(1), name = "../../databases/app")

        val copy = receive()!!

        copy.name shouldBe "app.torrent"
        copy.parentFile!!.parentFile shouldBe folder
    }

    @Test
    fun `a file without a name can be received`() {
        offer(byteArrayOf(1))
        receive()!!.name shouldBe "torrent.torrent"
    }

    @Test
    fun `a file that is too large is not kept`() {
        offer(ByteArray(20 * 1024 * 1024 + 1))
        receive()!!.exists() shouldBe false
    }

    @Test
    fun `an app that fails while it gives its file does not stop this one`() {
        listOf(SecurityException("no right"), IllegalStateException("failure of the other app")).forEach { error ->
            shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { throw error }
            receive()!!.exists() shouldBe false
        }
    }

    @Test
    fun `the links are left as they are`() {
        receive("magnet:?xt=urn:btih:dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c".toUri()) shouldBe null
        receive("file:///data/data/other".toUri()) shouldBe null
    }

    @Test
    fun `the copies of the last days are deleted`() {
        val old = File(folder, "old").apply { mkdirs() }
        old.resolve("a.torrent").writeText("a")
        old.setLastModified(System.currentTimeMillis() - 2.days.inWholeMilliseconds)
        offer(byteArrayOf(1))

        val copy = receive()!!

        old.exists() shouldBe false
        copy.exists() shouldBe true
    }
}
