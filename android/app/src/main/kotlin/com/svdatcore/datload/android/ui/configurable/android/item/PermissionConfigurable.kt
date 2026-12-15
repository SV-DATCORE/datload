package com.svdatcore.datload.android.ui.configurable.android.item

import com.svdatcore.datload.android.pages.onboarding.permissions.AppPermission
import com.svdatcore.datload.shared.ui.configurable.Configurable
import com.svdatcore.datload.shared.util.EmptyStringSource
import com.svdatcore.core.util.compose.StringSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class PermissionConfigurable(
    title: StringSource,
    description: StringSource,
    backedBy: MutableStateFlow<AppPermission>,
    describe: () -> StringSource = { EmptyStringSource },
    enabled: StateFlow<Boolean> = DefaultEnabledValue,
    visible: StateFlow<Boolean> = DefaultVisibleValue,
) : Configurable<AppPermission>(
    title = title,
    description = description,
    backedBy = backedBy,
    describe = {
        describe()
    },
    enabled = enabled,
    visible = visible,
) {
    object Key : Configurable.Key

    override fun getKey() = Key
}
