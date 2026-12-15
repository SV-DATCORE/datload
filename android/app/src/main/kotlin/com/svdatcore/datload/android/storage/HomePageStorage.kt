package com.svdatcore.datload.android.storage

import androidx.datastore.core.DataStore
import com.svdatcore.datload.android.pages.home.HomePageStateToPersist
import com.svdatcore.datload.android.pages.home.sortBy
import com.svdatcore.datload.shared.util.ConfigBaseSettingsByJson

class HomePageStorage(
    dataStore: DataStore<HomePageStateToPersist>,
) : ConfigBaseSettingsByJson<HomePageStateToPersist>(
    dataStore = dataStore,
) {
    val sortBy = from(HomePageStateToPersist.sortBy)
}
