package com.svdatcore.datload.shared.util.quota

import androidx.datastore.core.DataStore
import com.svdatcore.core.util.flow.mapTwoWayStateFlow
import com.svdatcore.datload.shared.util.ConfigBaseSettingsByJson
import kotlinx.coroutines.flow.MutableStateFlow

class DataQuotaStorage(
    dataStore: DataStore<DataQuota>,
) : ConfigBaseSettingsByJson<DataQuota>(dataStore) {
    val quota: MutableStateFlow<DataQuota> = data

    val isEnabled = quota.mapTwoWayStateFlow(
        map = { it.isEnabled },
        unMap = { copy(isEnabled = it) },
    )
    val maxBytes = quota.mapTwoWayStateFlow(
        map = { it.maxBytes },
        unMap = { copy(maxBytes = it) },
    )
    val periodHours = quota.mapTwoWayStateFlow(
        map = { it.periodHours },
        unMap = { copy(periodHours = it) },
    )
}
