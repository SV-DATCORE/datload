package com.svdatcore.datload.shared.util

import androidx.compose.runtime.Immutable
import com.svdatcore.datload.integration.model.AddDownloadOptionsFromIntegration
import com.svdatcore.datload.integration.model.AddDownloadsFromIntegration
import com.svdatcore.datload.integration.model.HLSDownloadCredentialsFromIntegration
import com.svdatcore.datload.integration.model.HttpDownloadCredentialsFromIntegration
import com.svdatcore.datload.integration.model.IDownloadCredentialsFromIntegration
import com.svdatcore.datload.shared.pages.adddownload.AddDownloadCredentialsInUiProps
import com.svdatcore.datload.shared.pages.adddownload.ImportOptions
import com.svdatcore.datload.shared.pages.adddownload.SilentImportOptions
import com.svdatcore.core.downloader.downloaditem.hls.HLSDownloadCredentials
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadCredentials

@Immutable
data class AddDownloadIntegrationRequestInUi(
    val addDownloadCredentials: List<AddDownloadCredentialsInUiProps>,
    val options: ImportOptions,
)

fun AddDownloadOptionsFromIntegration.toImportOptions(): ImportOptions {
    return ImportOptions(
        silentImport = if (silentAdd) {
            SilentImportOptions(
                silentDownload = silentStart
            )
        } else null
    )
}

fun AddDownloadsFromIntegration.toAddDownloadIntegrationRequestInUi(): AddDownloadIntegrationRequestInUi {
    val list = items
    val options = options
    return AddDownloadIntegrationRequestInUi(
        list.map {
            it.toAddDownloadCredentialsInUi()
        },
        options = options.toImportOptions()
    )
}

fun IDownloadCredentialsFromIntegration.toAddDownloadCredentialsInUi(): AddDownloadCredentialsInUiProps {
    val integrationCredentials = this
    val credentials = when (integrationCredentials) {
        is HttpDownloadCredentialsFromIntegration -> {
            HttpDownloadCredentials(
                link = integrationCredentials.link,
                headers = integrationCredentials.headers,
                downloadPage = integrationCredentials.downloadPage,
            )
        }

        is HLSDownloadCredentialsFromIntegration -> {
            HLSDownloadCredentials(
                link = integrationCredentials.link,
                headers = integrationCredentials.headers,
                downloadPage = integrationCredentials.downloadPage,
            )
        }
    }
    return AddDownloadCredentialsInUiProps(
        credentials = credentials,
        extraConfig = AddDownloadCredentialsInUiProps.Configs(
            suggestedName = integrationCredentials.suggestedName,
        )
    )
}
