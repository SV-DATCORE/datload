package com.svdatcore.datload.shared.storage

import androidx.datastore.core.DataStore
import com.svdatcore.datload.shared.util.ConfigBaseSettingsByJson
import com.svdatcore.datload.shared.util.proxy.IProxyStorage
import com.svdatcore.datload.shared.util.proxy.ProxyData

class ProxyDatastoreStorage(
    dataStore: DataStore<ProxyData>,
) : IProxyStorage, ConfigBaseSettingsByJson<ProxyData>(dataStore) {
    override val proxyDataFlow = data
}
