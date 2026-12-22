package com.svdatcore.datload.desktop.storage

import androidx.datastore.core.DataStore
import com.svdatcore.core.util.flow.mapTwoWayStateFlow
import com.svdatcore.datload.desktop.antivirus.AntivirusCommand
import com.svdatcore.datload.shared.util.ConfigBaseSettingsByJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable

/** @property antivirusCommand empty for the antivirus of this computer */
@Serializable
data class DownloadToolsSettings(
    val isClipboardWatched: Boolean = false,
    val isAntivirusEnabled: Boolean = false,
    val antivirusCommand: String = "",
) {
    fun antivirus(): AntivirusCommand? {
        return if (antivirusCommand.isBlank()) AntivirusCommand.installed() else AntivirusCommand.parse(antivirusCommand)
    }
}

class DownloadToolsStorage(
    dataStore: DataStore<DownloadToolsSettings>,
) : ConfigBaseSettingsByJson<DownloadToolsSettings>(dataStore) {
    val settings: MutableStateFlow<DownloadToolsSettings> = data

    val isClipboardWatched = settings.mapTwoWayStateFlow(
        map = { it.isClipboardWatched },
        unMap = { copy(isClipboardWatched = it) },
    )
    val isAntivirusEnabled = settings.mapTwoWayStateFlow(
        map = { it.isAntivirusEnabled },
        unMap = { copy(isAntivirusEnabled = it) },
    )
    val antivirusCommand = settings.mapTwoWayStateFlow(
        map = { it.antivirusCommand },
        unMap = { copy(antivirusCommand = it) },
    )
}
