package com.svdatcore.datload.shared.ui.configurable.item

import com.svdatcore.datload.shared.ui.configurable.Configurable
import com.svdatcore.datload.shared.util.EmptyStringSource
import com.svdatcore.core.util.compose.StringSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class ClickableConfigurable(
    title: StringSource,
    description: StringSource,
    val onClick: () -> Unit,
    enabled: StateFlow<Boolean> = DefaultEnabledValue,
    visible: StateFlow<Boolean> = DefaultVisibleValue,
) : Configurable<Unit>(
    title = title,
    description = description,
    backedBy = MutableStateFlow(Unit),
    describe = { EmptyStringSource },
    enabled = enabled,
    visible = visible,
) {
    object Key : Configurable.Key

    override fun getKey() = Key
}
