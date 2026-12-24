package com.svdatcore.datload.desktop.youtube.tools

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okio.Buffer
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ToolInstallerTest : FunSpec({
    val server = MockWebServer()
    beforeSpec { server.start() }
    afterSpec { server.close() }

    val direct = ToolPackage(
        tool = YouTubeTool.YT_DLP,
        repository = "yt-dlp/yt-dlp",
        assetName = "yt-dlp.exe",
        executableName = "yt-dlp.exe",
        archiveFolder = null,
        approximateBytes = 10,
    )
    val archived = ToolPackage(
        tool = YouTubeTool.FFMPEG,
        repository = "yt-dlp/FFmpeg-Builds",
        assetName = "ffmpeg.zip",
        executableName = "ffmpeg.exe",
        archiveFolder = "bin",
        approximateBytes = 10,
    )

    fun url(path: String) = server.url(path).toString().removeSuffix("/")
    fun installer(folder: File) = ToolInstaller(
        client = OkHttpClient(),
        folder = folder,
        endpoints = GithubEndpoints(api = url("/api"), downloads = url("/github")),
        now = { 1234L },
    )

    fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it) }

    fun serve(
        toolPackage: ToolPackage,
        content: ByteArray,
        digest: String? = "sha256:${sha256(content)}",
        link: String = url("/github/${toolPackage.repository}/releases/download/v1/${toolPackage.assetName}"),
    ) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                return when {
                    path == "/api/repos/${toolPackage.repository}/releases/latest" -> MockResponse.Builder().body(
                        """{"tag_name":"v1","assets":[{"name":"${toolPackage.assetName}","size":${content.size},
                            "digest":${digest?.let { "\"$it\"" }},"browser_download_url":"$link"}]}"""
                    ).build()

                    path.endsWith(toolPackage.assetName) ->
                        MockResponse.Builder().body(Buffer().write(content)).build()

                    else -> MockResponse.Builder().code(404).build()
                }
            }
        }
    }

    fun zip(vararg entries: Pair<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    fun File.allFiles() = walkTopDown().filter { it.isFile }.map { it.relativeTo(this).invariantSeparatorsPath }.toList()

    test("installs a checked executable and remembers it") {
        val folder = tempdir()
        serve(direct, "program".toByteArray())
        val received = mutableListOf<Long>()

        val installed = installer(folder).install(direct) { bytes, _ -> received += bytes }

        installed.executable.readText() shouldBe "program"
        installed.version shouldBe "v1"
        received.last() shouldBe 7
        installer(folder).find(direct) shouldBe installed
    }

    test("an endless answer is refused before it fills the memory") {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse.Builder().body(Buffer().write(ByteArray(6_000_000) { ' '.code.toByte() })).build()
        }
        shouldThrow<IOException> { installer(tempdir()).install(direct) { _, _ -> } }
            .message.orEmpty() shouldContain "too long"
    }

    test("refuses a file whose checksum is wrong and leaves nothing behind") {
        val folder = tempdir()
        serve(direct, "tampered".toByteArray(), digest = "sha256:${sha256("program".toByteArray())}")

        shouldThrow<IOException> { installer(folder).install(direct) { _, _ -> } }

        folder.allFiles().shouldBeEmpty()
        installer(folder).find(direct).shouldBeNull()
    }

    test("refuses a file without any checksum") {
        val folder = tempdir()
        serve(direct, "program".toByteArray(), digest = null)
        shouldThrow<IOException> { installer(folder).install(direct) { _, _ -> } }
        folder.allFiles().shouldBeEmpty()
    }

    test("refuses a link that leaves the project's releases") {
        val folder = tempdir()
        serve(direct, "program".toByteArray(), link = url("/elsewhere/yt-dlp.exe"))
        shouldThrow<IOException> { installer(folder).install(direct) { _, _ -> } }
        folder.allFiles().shouldBeEmpty()
    }

    test("only extracts the wanted folder of an archive") {
        val folder = tempdir()
        serve(
            archived,
            zip(
                "ffmpeg-build/bin/ffmpeg.exe" to "ffmpeg",
                "ffmpeg-build/bin/avcodec.dll" to "library",
                "ffmpeg-build/doc/readme.html" to "doc",
                "ffmpeg-build/LICENSE.txt" to "license",
            ),
        )
        val installed = installer(folder).install(archived) { _, _ -> }
        installed.executable.readText() shouldBe "ffmpeg"
        installed.executable.parentFile.list()!!.sorted() shouldBe listOf("LICENSE.txt", "avcodec.dll", "ffmpeg.exe")
    }

    test("an archive can't write outside of its folder") {
        // its parent is checked too, and the temporary folder of the computer has the files of other programs
        val folder = tempdir().resolve("tools")
        serve(archived, zip("x/bin/ffmpeg.exe" to "ffmpeg", "x/bin/../../../../evil.exe" to "evil", "bin/..\\evil.dll" to "evil"))
        installer(folder).install(archived) { _, _ -> }
        folder.parentFile.walkTopDown().filter { it.name.startsWith("evil") }.toList().shouldBeEmpty()
    }

    test("an archive without the program is refused") {
        val folder = tempdir()
        serve(archived, zip("x/bin/other.exe" to "other"))
        shouldThrow<IOException> { installer(folder).install(archived) { _, _ -> } }
        folder.allFiles().shouldBeEmpty()
    }

    test("an update replaces the previous version") {
        val folder = tempdir()
        serve(direct, "old".toByteArray())
        val old = installer(folder).install(direct) { _, _ -> }
        serve(direct, "new".toByteArray())

        val updated = installer(folder).updateIfNeeded(direct)

        updated.shouldNotBeNull().executable.readText() shouldBe "new"
        old.executable.exists() shouldBe false
    }

    test("an up to date tool is not downloaded again") {
        val folder = tempdir()
        serve(direct, "same".toByteArray())
        val first = installer(folder).install(direct) { _, _ -> }
        val before = server.requestCount
        installer(folder).updateIfNeeded(direct)?.executable shouldBe first.executable
        server.requestCount shouldBe before + 1
    }

    test("a damaged record is the same as no tool") {
        val folder = tempdir()
        serve(direct, "program".toByteArray())
        installer(folder).install(direct) { _, _ -> }
        folder.walkTopDown().first { it.name == "installed.json" }.writeText("""{"folder":"../../evil"}""")
        installer(folder).find(direct).shouldBeNull()
    }
})
