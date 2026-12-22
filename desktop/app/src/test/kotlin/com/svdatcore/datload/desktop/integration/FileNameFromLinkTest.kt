package com.svdatcore.datload.desktop.integration

import com.svdatcore.core.util.FileNameValidator
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe

class FileNameFromLinkTest : FunSpec({
    context("a download without name gets one that the disk accepts") {
        withData(
            nameFn = { (link, _) -> link },
            "https://site.example/file.zip" to "file.zip",
            "https://site.example/file.zip?sig=abc" to "file.zip",
            "https://site.example/file.zip?path=a/b" to "file.zip",
            "https://site.example/my%20file.zip" to "my file.zip",
            "https://site.example/folder/" to "folder",
            "https://site.example/" to "site_example",
            "https://site.example/get?filename=report.pdf" to "report.pdf",
            // it must stay in the folder of the download
            "https://site.example/get?filename=../report.pdf" to ".. report.pdf",
            "https://site.example/12%3A30%3F.txt" to "12 30.txt",
        ) { (link, name) ->
            fileNameFromLink(link) shouldBe name
            FileNameValidator.isValidFileName(name) shouldBe true
        }
    }
})
