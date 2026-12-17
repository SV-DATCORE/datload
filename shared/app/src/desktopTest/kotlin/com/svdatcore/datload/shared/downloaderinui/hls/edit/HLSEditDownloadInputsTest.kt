package com.svdatcore.datload.shared.downloaderinui.hls.edit

import com.svdatcore.core.downloader.connection.Connection
import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.hls.HLSDownloadItem
import com.svdatcore.core.downloader.downloaditem.hls.HLSDownloadJobExtraConfig
import com.svdatcore.core.downloader.downloaditem.hls.HLSDownloader
import com.svdatcore.core.downloader.downloaditem.http.IHttpBasedDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.http.IHttpDownloadCredentials
import com.svdatcore.core.util.datasize.CommonSizeConvertConfigs
import com.svdatcore.core.util.datasize.ConvertSizeConfig
import com.svdatcore.datload.shared.downloaderinui.edit.CanEditDownloadResult
import com.svdatcore.datload.shared.downloaderinui.edit.DownloadConflictDetector
import com.svdatcore.datload.shared.downloaderinui.hls.HLSDownloaderInUi
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import okio.Buffer
import kotlin.time.Duration.Companion.seconds

private const val LINK = "https://example.org/film/index.m3u8"
private const val NEW_LINK = "https://example.org/new/index.m3u8"

private object TestUnits : SizeAndSpeedUnitProvider {
    override val sizeUnit = MutableStateFlow<ConvertSizeConfig>(CommonSizeConvertConfigs.BinaryBytes)
    override val speedUnit = MutableStateFlow<ConvertSizeConfig>(CommonSizeConvertConfigs.BinaryBytes)
}

/** The links which have no playlist are refused, as the expired ones. */
private class PlaylistClient(private val playlists: Map<String, suspend () -> String>) : HttpDownloaderClient() {
    override suspend fun actualHead(credentials: IHttpDownloadCredentials, start: Long?, end: Long?) =
        error("a playlist is always read")

    override suspend fun actualConnect(
        credentials: IHttpBasedDownloadCredentials,
        start: Long?,
        end: Long?,
    ): Connection<HttpResponseInfo> {
        val playlist = playlists[credentials.link]?.invoke()
        return Connection(
            source = Buffer().writeUtf8(playlist.orEmpty()),
            contentLength = -1,
            responseInfo = HttpResponseInfo(
                statusCode = if (playlist == null) 403 else 200,
                message = "",
                requestUrl = credentials.link,
                responseHeaders = mapOf("content-type" to "application/vnd.apple.mpegurl"),
            ),
        )
    }
}

class HLSEditDownloadInputsTest : FunSpec({
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    afterSpec { scope.cancel() }
    val paused = HLSDownloadItem(
        id = 7, folder = "out", name = "film.ts", link = LINK, dateAdded = 1,
        status = DownloadStatus.Paused, duration = 8.0,
    )

    fun playlist(vararg segments: String) =
        (listOf("#EXTM3U", "#EXT-X-TARGETDURATION:4") + segments.flatMap { listOf("#EXTINF:4,", it) } + "#EXT-X-ENDLIST")
            .joinToString("\n")

    fun edit(vararg playlists: Pair<String, suspend () -> String>): HLSEditDownloadInputs {
        val client = PlaylistClient(mapOf(*playlists))
        return HLSDownloaderInUi(HLSDownloader(lazy { client }), TestUnits).createEditDownloadInputs(
            currentDownloadItem = MutableStateFlow(paused),
            editedDownloadItem = MutableStateFlow(paused),
            conflictDetector = mockk<DownloadConflictDetector>(),
            scope = scope,
        )
    }

    /** the links of the segments that the download will receive */
    fun HLSEditDownloadInputs.givenSegments() = (downloadJobConfig.value as HLSDownloadJobExtraConfig?)
        ?.hlsManifest?.mediaSegments()?.map { it.uri() }

    test("a new link is given with the list of its segments") {
        val inputs = edit(NEW_LINK to { playlist("/new/a.ts", "/new/b.ts") })
        eventually(5.seconds) { inputs.responseResult.value?.isFailure shouldBe true }
        inputs.givenSegments() shouldBe null

        inputs.setLink(NEW_LINK)

        eventually(5.seconds) { inputs.canEditDownloadResult.value shouldBe CanEditDownloadResult.CanEdit(emptyList()) }
        inputs.givenSegments() shouldBe listOf("/new/a.ts", "/new/b.ts")
        paused.copy().also(inputs::applyEditedItemTo).link shouldBe NEW_LINK
    }

    test("a change saved before the answer of the server does not give the segments of the previous link") {
        val answer = CompletableDeferred<String>()
        val inputs = edit(LINK to { playlist("/film/a.ts", "/film/b.ts") }, NEW_LINK to { answer.await() })
        eventually(5.seconds) { inputs.givenSegments() shouldBe listOf("/film/a.ts", "/film/b.ts") }

        inputs.setLink(NEW_LINK)

        eventually(5.seconds) { inputs.isLinkLoading.value shouldBe true }
        eventually(5.seconds) { inputs.canEditDownloadResult.value.shouldBeInstanceOf<CanEditDownloadResult.CanEdit>() }
        inputs.givenSegments() shouldBe null
    }
})
