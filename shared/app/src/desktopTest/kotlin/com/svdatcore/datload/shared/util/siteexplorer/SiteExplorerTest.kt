package com.svdatcore.datload.shared.util.siteexplorer

import com.svdatcore.datload.shared.util.localDownloaderClient
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Headers.Companion.headersOf
import java.net.InetAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

/** `host/path` gives the answer */
private class FakeSites(private val answers: Map<String, MockResponse>) : Dispatcher(), AutoCloseable {
    val requests = CopyOnWriteArrayList<String>()
    private val server = MockWebServer().apply {
        dispatcher = this@FakeSites
        start(InetAddress.getLoopbackAddress(), 0)
    }
    val port get() = server.port

    override fun dispatch(request: RecordedRequest): MockResponse {
        val address = request.headers["Host"].orEmpty().substringBefore(':') + request.target
        requests += address
        return answers[address] ?: MockResponse(code = 404)
    }

    override fun close() = server.close()
}

private fun page(html: String) = MockResponse(headers = headersOf("Content-Type", "text/html; charset=utf-8"), body = html)

class SiteExplorerTest : FunSpec({
    val client = localDownloaderClient()

    suspend fun FakeSites.explore(
        path: String = "site.example/",
        depth: Int = 1,
        isFolderOnly: Boolean = false,
        explorer: SiteExplorer = SiteExplorer(client),
    ): SiteExploration {
        val address = "http://${path.replaceFirst("/", ":$port/")}"
        val request = SiteExplorationRequest(SiteAddress.parse(address, isFolderOnly).shouldNotBeNull(), depth)
        return withTimeout(20.seconds) { explorer.explore(request).toList().last() }.also {
            withClue("the end must be said") { it.isFinished shouldBe true }
        }
    }

    fun SiteExploration.names() = files.map { it.name }

    test("the files are found from page to page, once, up to the asked depth") {
        FakeSites(
            mapOf(
                "site.example/" to page("""<a href="/a">a</a> <a href="/a#x">a</a> <a href="one.zip">1</a>"""),
                "site.example/a" to page("""<a href="/">back</a> <a href="/b">b</a> <a href="/one.zip">1</a> <img src="two.png">"""),
                "site.example/b" to page("""<a href="three.pdf">3</a>"""),
            )
        ).use { sites ->
            sites.explore(depth = 0).names() shouldBe listOf("one.zip")
            sites.requests shouldBe listOf("site.example/")
            sites.explore(depth = 1).run {
                names() shouldContainExactlyInAnyOrder listOf("one.zip", "two.png")
                visitedPages shouldBe 2
                files.first { it.name == "two.png" }.page shouldBe "http://site.example:${sites.port}/a"
            }
            sites.requests.clear()
            sites.explore(depth = 3).names() shouldContainExactlyInAnyOrder listOf("one.zip", "two.png", "three.pdf")
            sites.requests shouldContainExactlyInAnyOrder listOf("site.example/", "site.example/a", "site.example/b")
        }
    }

    test("the pages of other sites are never opened, their files are offered") {
        FakeSites(
            mapOf(
                "site.example/" to page(
                    """<a href="http://other.example/">x</a> <a href="http://cdn.example/f.mp4">f</a> <a href="/away">y</a>"""
                ),
                "site.example/away" to MockResponse(code = 302, headers = headersOf("Location", "http://other.example/in")),
                "other.example/in" to page("""<a href="hidden.zip">1</a>"""),
            )
        ).use { sites ->
            // the redirection goes to the port 80 of localhost, nothing answers there
            sites.explore(depth = 2).names() shouldBe listOf("f.mp4")
            sites.requests.none { it.startsWith("other.example") } shouldBe true
        }
    }

    test("a link which does not look like a file is offered when it is one, without receiving it") {
        val file = MockResponse.Builder()
            .setHeader("Content-Type", "application/zip")
            .setHeader("Content-Disposition", "attachment; filename=\"real name.zip\"")
            .body("0".repeat(10_000_000))
            .throttleBody(1024, 1, TimeUnit.SECONDS)
            .build()
        FakeSites(
            mapOf("site.example/" to page("""<a href="/get?id=5">x</a>"""), "site.example/get?id=5" to file)
        ).use { sites ->
            sites.explore().files.single().run {
                name shouldBe "real name.zip"
                size shouldBe 10_000_000
            }
        }
    }

    test("a broken page does not stop the others, the first one explains the failure") {
        FakeSites(
            mapOf(
                "site.example/" to page("""<a href="/broken">x</a> <a href="/good">y</a>"""),
                "site.example/good" to page("""<a href="a.zip">1</a>"""),
            )
        ).use { sites ->
            sites.explore().run {
                names() shouldBe listOf("a.zip")
                failedPages shouldBe 1
                startFailure.shouldBeNull()
            }
            sites.explore("site.example/none").run {
                files.shouldBeEmpty()
                startFailure.shouldNotBeNull()
            }
        }
    }

    test("the exploration can stay in the folder of the first page") {
        FakeSites(
            mapOf(
                "site.example/docs/" to page("""<a href="../">up</a> <a href="in/">in</a>"""),
                "site.example/docs/in/" to page("""<a href="a.zip">1</a>"""),
                "site.example/" to page("""<a href="b.zip">1</a>"""),
            )
        ).use { sites ->
            sites.explore("site.example/docs/", isFolderOnly = true).names() shouldBe listOf("a.zip")
            sites.explore("site.example/docs/").names() shouldContainExactlyInAnyOrder listOf("a.zip", "b.zip")
        }
    }

    test("a site without end is not followed for ever") {
        FakeSites(mapOf("site.example/" to page((1..50).joinToString("") { """<a href="/p$it">x</a> <img src="$it.png">""" })))
            .use { sites ->
                sites.explore(explorer = SiteExplorer(client, maxPages = 10, maxFiles = 20)).run {
                    isLimitReached shouldBe true
                    knownPages shouldBe 10
                    files.size shouldBe 20
                }
                sites.requests.size shouldBe 10
            }
    }

    test("the exploration stops at once, even in a slow page") {
        val slow = MockResponse.Builder()
            .setHeader("Content-Type", "text/html")
            .body("x".repeat(100_000))
            .throttleBody(10, 1, TimeUnit.SECONDS)
            .build()
        FakeSites(mapOf("site.example/" to page("""<a href="/slow">x</a>"""), "site.example/slow" to slow)).use { sites ->
            val address = SiteAddress.parse("http://site.example:${sites.port}/").shouldNotBeNull()
            withTimeout(5.seconds) {
                SiteExplorer(client).explore(SiteExplorationRequest(address, 1)).first { it.knownPages == 2 }
            }
        }
    }
})
