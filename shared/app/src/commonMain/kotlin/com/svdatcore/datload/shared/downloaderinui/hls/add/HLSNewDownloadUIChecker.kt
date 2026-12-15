package com.svdatcore.datload.shared.downloaderinui.hls.add

import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.add.NewDownloadUiChecker
import com.svdatcore.datload.shared.downloaderinui.LinkCheckerFactory
import com.svdatcore.core.downloader.downloaditem.hls.HLSDownloadCredentials
import com.svdatcore.datload.shared.downloaderinui.hls.HLSLinkChecker
import com.svdatcore.core.downloader.downloaditem.hls.HLSResponseInfo
import com.svdatcore.datload.shared.util.DownloadSystem
import kotlinx.coroutines.CoroutineScope

class HLSNewDownloadUIChecker(
    initCredentials: HLSDownloadCredentials,
    linkCheckerFactory: LinkCheckerFactory<HLSDownloadCredentials, HLSResponseInfo, DownloadSize.Duration, HLSLinkChecker>,
    initialFolder: String,
    initialName: String,
    downloadSystem: DownloadSystem,
    scope: CoroutineScope,
) : NewDownloadUiChecker<HLSDownloadCredentials, HLSResponseInfo, DownloadSize.Duration, HLSLinkChecker>(
    initialCredentials = initCredentials,
    linkCheckerFactory = linkCheckerFactory,
    initialFolder = initialFolder,
    initialName = initialName,
    downloadSystem = downloadSystem,
    scope = scope,
) {
}
