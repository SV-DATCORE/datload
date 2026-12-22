package com.svdatcore.datload.shared.pages.editdownload

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.svdatcore.core.downloader.connection.IResponseInfo
import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.datload.shared.downloaderinui.CredentialAndItemMapper
import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.DownloaderInUiRegistry
import com.svdatcore.datload.shared.downloaderinui.LinkChecker
import com.svdatcore.datload.shared.downloaderinui.TADownloaderInUI
import com.svdatcore.datload.shared.downloaderinui.edit.EditDownloadInputs
import com.svdatcore.datload.shared.util.DownloadSystem
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

private typealias TALinkChecker = LinkChecker<IDownloadCredentials, IResponseInfo, DownloadSize>
private typealias TAEditDownloadInputs = EditDownloadInputs<IDownloadItem, IDownloadCredentials, IResponseInfo,
        DownloadSize, TALinkChecker, CredentialAndItemMapper<IDownloadCredentials, IDownloadItem>>

@OptIn(ExperimentalCoroutinesApi::class)
class BaseEditDownloadComponentTest : FunSpec({
    beforeSpec { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    afterSpec { Dispatchers.resetMain() }

    val usable = mockk<IDownloadCredentials>()
    val unusable = mockk<IDownloadCredentials>()

    class Bench {
        val item = CompletableDeferred<IDownloadItem>()
        val inputs = mockk<TAEditDownloadInputs>(relaxed = true) {
            every { responseResult } returns MutableStateFlow(null)
        }
        val answers = mutableListOf<String>()
        private val downloader = mockk<TADownloaderInUI> {
            every { adaptCredentials(usable) } returns usable
            every { adaptCredentials(unusable) } returns null
            every { createEditDownloadInputs(any(), any(), any(), any()) } returns inputs
        }
        private val component = BaseEditDownloadComponent(
            ctx = DefaultComponentContext(LifecycleRegistry()),
            downloadErrorDialogManager = mockk(),
            downloaderInUiRegistry = mockk<DownloaderInUiRegistry> { every { getDownloaderOf(any()) } returns downloader },
            iconProvider = mockk(),
            downloadSystem = mockk<DownloadSystem> { coEvery { getDownloadItemById(any()) } coAnswers { item.await() } },
            onRequestClose = {},
            downloadId = 1,
            acceptEdit = MutableStateFlow(true),
            onEdited = { _, _ -> },
        )

        fun receive(credentials: IDownloadCredentials) = component.importCredential(
            credentials,
            onImported = { answers += "imported" },
            onRefused = { answers += "refused" },
        )
    }

    test("a received link replaces the one of the download when it can, otherwise the caller is told") {
        val bench = Bench().apply { item.complete(mockk()) }
        bench.receive(usable)
        bench.receive(unusable)
        bench.answers shouldBe listOf("imported", "refused")
        verify(exactly = 1) { bench.inputs.importCredentials(usable) }
    }

    test("a link received before the download is loaded gets the same answer a bit later") {
        val bench = Bench()
        bench.receive(unusable)
        bench.answers shouldBe emptyList()
        bench.item.complete(mockk())
        bench.answers shouldBe listOf("refused")
    }
})
