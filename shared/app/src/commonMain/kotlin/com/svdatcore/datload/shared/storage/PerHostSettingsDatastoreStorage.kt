package com.svdatcore.datload.shared.storage

import androidx.datastore.core.DataStore
import com.svdatcore.datload.shared.util.ConfigBaseSettingsByJson
import com.svdatcore.datload.shared.util.perhostsettings.IPerHostSettingsStorage
import com.svdatcore.datload.shared.util.perhostsettings.PerHostSettingsItem
import kotlinx.coroutines.flow.MutableStateFlow

class PerHostSettingsDatastoreStorage(
    dataStore: DataStore<List<PerHostSettingsItem>>,
) : IPerHostSettingsStorage, ConfigBaseSettingsByJson<List<PerHostSettingsItem>>(dataStore) {
    override val perHostSettingsFlow: MutableStateFlow<List<PerHostSettingsItem>> = data
}
