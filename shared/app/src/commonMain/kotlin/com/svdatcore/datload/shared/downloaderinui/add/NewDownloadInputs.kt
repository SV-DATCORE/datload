package com.svdatcore.datload.shared.downloaderinui.add

import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.LinkChecker
import com.svdatcore.datload.shared.ui.configurable.Configurable
import com.svdatcore.datload.shared.util.perhostsettings.PerHostSettingsItem
import com.svdatcore.core.downloader.connection.IResponseInfo
import com.svdatcore.core.downloader.downloaditem.DownloadJobExtraConfig
import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.flow.mapStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

abstract class NewDownloadInputs<
        TDownloadItem : IDownloadItem,
        TCredentials : IDownloadCredentials,
        TResponseInfoType : IResponseInfo,
        TDownloadSize : DownloadSize,
        TLinkChecker : LinkChecker<TCredentials, TResponseInfoType, TDownloadSize>,
        >(
    val newDownloadUiChecker: NewDownloadUiChecker<TCredentials, TResponseInfoType, TDownloadSize, TLinkChecker>
) {
    val openedTime = System.currentTimeMillis()

    val name = newDownloadUiChecker.name
    val folder = newDownloadUiChecker.folder
    val credentials = newDownloadUiChecker.credentials
    val downloadSize = newDownloadUiChecker.downloadSize
    abstract val downloadItem: StateFlow<TDownloadItem>
    abstract val downloadJobConfig: StateFlow<DownloadJobExtraConfig?>
    abstract val configurableList: List<Configurable<*>>

    abstract fun applyHostSettingsToExtraConfig(extraConfig: PerHostSettingsItem)

    fun setCredentials(credentials: TCredentials) {
        newDownloadUiChecker.credentials.update { credentials }
    }

    abstract fun downloadSizeToStringSource(downloadSize: TDownloadSize): StringSource?

    val lengthStringFlow: StateFlow<StringSource> = downloadSize.mapStateFlow {
        it
            ?.let(::downloadSizeToStringSource)
            ?: Res.string.unknown.asStringSource()
    }

    fun getLengthString(): StringSource {
        return lengthStringFlow.value
    }

    fun getUniqueId(): NewDownloadInputsUniqueIdType = hashCode()
}
typealias TANewDownloadInputs = NewDownloadInputs<IDownloadItem, IDownloadCredentials, IResponseInfo, DownloadSize, LinkChecker<IDownloadCredentials, IResponseInfo, DownloadSize>>
typealias NewDownloadInputsUniqueIdType = Int
