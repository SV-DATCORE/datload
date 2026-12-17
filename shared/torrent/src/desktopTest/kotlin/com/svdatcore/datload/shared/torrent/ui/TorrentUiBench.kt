package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.util.datasize.CommonSizeConvertConfigs
import com.svdatcore.core.util.datasize.ConvertSizeConfig
import com.svdatcore.datload.shared.torrent.download.FakeTorrentEngine
import com.svdatcore.datload.shared.torrent.download.TorrentDownloader
import com.svdatcore.datload.shared.torrent.metadata.TorrentFileClient
import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadata
import com.svdatcore.datload.shared.torrent.metadata.TorrentSource
import com.svdatcore.datload.shared.torrent.testWebClient
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.datload.shared.util.SizeAndSpeedUnitProvider
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapperRegistry
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow

object TestUnits : SizeAndSpeedUnitProvider {
    override val sizeUnit = MutableStateFlow<ConvertSizeConfig>(CommonSizeConvertConfigs.BinaryBytes)
    override val speedUnit = MutableStateFlow<ConvertSizeConfig>(CommonSizeConvertConfigs.BinaryBytes)
}

class TorrentUiBench(
    val engine: FakeTorrentEngine = FakeTorrentEngine(),
    savedMetadata: (Long) -> TorrentMetadata? = { null },
) {
    val downloadSystem = mockk<DownloadSystem> {
        every { errorMapperRegistry } returns DownloadErrorMapperRegistry(listOf(TorrentDownloadErrorMapper))
        coEvery { getDownloadItemsBy(any()) } returns emptyList()
    }
    private val source = TorrentSource(engine, TorrentFileClient(lazy { testWebClient() }))
    val downloaderInUi = TorrentDownloaderInUi(TorrentDownloader(engine, source), source, TestUnits, savedMetadata)
}
