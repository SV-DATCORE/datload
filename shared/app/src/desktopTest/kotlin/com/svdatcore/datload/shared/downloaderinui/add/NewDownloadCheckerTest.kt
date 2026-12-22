package com.svdatcore.datload.shared.downloaderinui.add

import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials
import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.LinkChecker
import com.svdatcore.datload.shared.util.DownloadSystem
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow

class NewDownloadCheckerTest : FunSpec({
    class SilentLinkChecker(link: HttpDownloadCredentials) :
        LinkChecker<HttpDownloadCredentials, HttpResponseInfo, DownloadSize.Bytes>(link) {
        override val suggestedName = MutableStateFlow<String?>(null)
        override val downloadSize = MutableStateFlow<DownloadSize.Bytes?>(null)
        override fun infoUpdated(responseInfo: HttpResponseInfo?) = Unit
        override suspend fun actualCheck(credentials: HttpDownloadCredentials): HttpResponseInfo =
            error("the server is not needed to know whether a file can be added")
    }

    val folder = tempdir()
    fun checker() = NewDownloadChecker(
        initialName = "",
        initialFolder = folder.path,
        linkChecker = SilentLinkChecker(HttpDownloadCredentials(link = "http://localhost/file.zip")),
        downloadSystem = mockk<DownloadSystem> { coEvery { getDownloadItemsBy(any()) } returns emptyList() },
    )

    test("a file can be added once it has a name") {
        val checker = checker()
        checker.check()
        checker.canAddResult.value shouldBe CanAddResult.InvalidFileName

        checker.changeName("file.zip")
        checker.check()
        checker.canAdd.value shouldBe true
    }

    test("the answer is forgotten as soon as the file is another one") {
        val checker = checker()
        checker.changeName("file.zip")
        checker.check()

        checker.changeName("other.zip")
        checker.canAddResult.value shouldBe null
        checker.check()
        checker.canAdd.value shouldBe true

        checker.changeFolder(folder.resolve("music").path)
        checker.canAddResult.value shouldBe null
    }
})
