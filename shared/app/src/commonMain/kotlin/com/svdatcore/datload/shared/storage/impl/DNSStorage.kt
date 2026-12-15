package com.svdatcore.datload.shared.storage.impl

import androidx.datastore.core.DataStore
import com.svdatcore.datload.shared.storage.DnsSettings
import com.svdatcore.datload.shared.storage.IDNSSettingsStorage
import com.svdatcore.datload.shared.util.ConfigBaseSettingsByJson
import com.svdatcore.datload.shared.util.dns.DNSOption
import com.svdatcore.datload.shared.util.dns.DnsOptionProvider
import com.svdatcore.datload.shared.util.dns.toDnsOptionOrDefault
import com.svdatcore.core.util.singleEntryCache
import kotlinx.coroutines.flow.MutableStateFlow

class DNSStorage(
    dataStore: DataStore<DnsSettings>,
) : IDNSSettingsStorage,
    ConfigBaseSettingsByJson<DnsSettings>(dataStore),
    DnsOptionProvider {
    override val dnsSettingsFlow: MutableStateFlow<DnsSettings> = data

    val lastCachedValue = singleEntryCache<DnsSettings, DNSOption>()
    override fun getDNSOption(): DNSOption {
        return lastCachedValue.getOrCreate(dnsSettingsFlow.value) {
            it.toDnsOptionOrDefault()
        }
    }
}
