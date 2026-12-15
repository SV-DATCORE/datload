package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.util.datasize.CommonSizeConvertConfigs
import com.svdatcore.core.util.datasize.ConvertSizeConfig
import com.svdatcore.datload.desktop.youtube.download.FakeEngine
import com.svdatcore.datload.desktop.youtube.download.SpeedLimits
import com.svdatcore.datload.desktop.youtube.download.YouTubeDownloader
import com.svdatcore.datload.desktop.youtube.format.FormatMemory
import com.svdatcore.datload.desktop.youtube.tools.YouTubeToolbox
import com.svdatcore.datload.desktop.youtube.videoInfo
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapperRegistry
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow

const val VIDEO_LINK = "https://youtu.be/aqz-KE-bpKQ"

object TestUnits : SizeAndSpeedUnitProvider {
    override val sizeUnit = MutableStateFlow<ConvertSizeConfig>(CommonSizeConvertConfigs.BinaryBytes)
    override val speedUnit = MutableStateFlow<ConvertSizeConfig>(CommonSizeConvertConfigs.BinaryBytes)
}

class UiTestBench(
    scope: CoroutineScope,
    val engine: FakeEngine = FakeEngine(info = { videoInfo(videoId = it.videoId) }),
    toolbox: YouTubeToolbox = mockk(relaxed = true),
) {
    val formatMemory = MutableStateFlow(FormatMemory())
    val components = YouTubeComponents(toolbox, scope)
    val downloadSystem = mockk<DownloadSystem> {
        every { errorMapperRegistry } returns DownloadErrorMapperRegistry(emptyList())
        coEvery { getDownloadItemsBy(any()) } returns emptyList()
    }
    val downloaderInUi = YouTubeDownloaderInUi(
        downloader = YouTubeDownloader(engine, SpeedLimits(MutableStateFlow(0L))),
        engine = engine,
        formatMemory = formatMemory,
        components = components,
        sizeAndSpeedUnitProvider = TestUnits,
    )
}
