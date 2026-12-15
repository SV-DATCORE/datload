package com.svdatcore.datload.shared.ui.configurable.item

import com.svdatcore.datload.shared.ui.configurable.BaseLongConfigurable
import com.svdatcore.datload.shared.ui.configurable.Configurable
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.datasize.SizeConverter
import com.svdatcore.core.util.datasize.SizeUnit
import com.svdatcore.core.util.datasize.SizeWithUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class ToggleableSpeedLimitConfigurable(
    title: StringSource,
    description: StringSource,
    backedBy: MutableStateFlow<Long>,
    describe: (Long) -> StringSource,
    val defaultSpeed: (SizeUnit) -> Long = { currentUnit ->
        SizeConverter.sizeToBytes(
            SizeWithUnit(
                256.0,
                currentUnit
            )
        )
    },
    enabled: StateFlow<Boolean> = DefaultEnabledValue,
    visible: StateFlow<Boolean> = DefaultVisibleValue,
) : BaseLongConfigurable(
    title = title,
    description = description,
    backedBy = backedBy,
    describe = describe,
    range = 0..Long.MAX_VALUE,
    enabled = enabled,
    visible = visible,
) {
    object Key : Configurable.Key

    override fun getKey() = Key
}
