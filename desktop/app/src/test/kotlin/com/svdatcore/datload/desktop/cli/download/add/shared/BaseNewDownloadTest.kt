package com.svdatcore.datload.desktop.cli.download.add.shared

import com.github.ajalt.clikt.command.parse
import com.github.ajalt.clikt.core.UsageError
import com.svdatcore.datload.integration.model.HttpDownloadCredentialsFromIntegration
import com.svdatcore.datload.integration.model.NewDownloadTask
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import java.io.File

/** Keeps what would be sent to the app. */
private class DownloadNotSent : BaseNewDownload("http") {
    val link by linkOption()
    val headers by headersOption()
    lateinit var task: NewDownloadTask

    override fun createDownload() = HttpDownloadCredentialsFromIntegration(link, headers.toMap(), downloadPage)
    override suspend fun run() {
        task = createTask()
    }
}

private suspend fun parse(vararg options: String): NewDownloadTask {
    val command = DownloadNotSent()
    command.parse(listOf("--link", "https://site.example/a.zip") + options)
    return command.task
}

class BaseNewDownloadTest : FunSpec({
    context("the value of a header is complete") {
        withData(
            nameFn = { (option, _) -> option },
            "Cookie: session=abc; id=1" to ("Cookie" to "session=abc; id=1"),
            "Referer: https://site.example/?a=b" to ("Referer" to "https://site.example/?a=b"),
            "Referer=https://site.example/" to ("Referer" to "https://site.example/"),
            "X-Simple:1" to ("X-Simple" to "1"),
        ) { (option, header) ->
            val source = parse("--header", option).downloadSource as HttpDownloadCredentialsFromIntegration
            source.headers shouldBe mapOf(header)
        }
    }

    context("a wrong option is explained before anything is sent to the app") {
        withData(
            listOf("--header", "Cookie"),
            listOf("--header", ": abc"),
            listOf("--name", "a/b.mp4"),
            listOf("--download-page", "garbage"),
        ) { options ->
            shouldThrow<UsageError> { parse(*options.toTypedArray()) }
        }
    }

    test("the name and the download page are sent") {
        val task = parse("--name", "a.mp4", "--download-page", "https://site.example/page")
        task.name shouldBe "a.mp4"
        task.downloadSource.downloadPage shouldBe "https://site.example/page"
    }

    test("the folder is the one seen from the terminal of the user, the app runs in another one") {
        val current = File("").absolutePath
        parse("--folder", ".").folder shouldBe current
        parse("--folder", "films").folder shouldBe File(current, "films").path
        parse("--folder", current).folder shouldBe current
        parse().folder shouldBe null
    }
})
