package com.svdatcore.datload.shared.settings

import com.svdatcore.datload.shared.ui.configurable.ConfigurableGroup
import com.svdatcore.datload.shared.util.BaseComponent
import com.svdatcore.datload.shared.util.mvi.ContainsEffects
import com.svdatcore.datload.shared.util.mvi.supportEffects
import com.arkivanov.decompose.ComponentContext
import kotlinx.coroutines.flow.StateFlow

abstract class BaseSettingsComponent(
    context: ComponentContext
) : BaseComponent(
    context
),
    ContainsEffects<BaseSettingsComponent.Effects> by supportEffects() {
    abstract val configurables: StateFlow<List<ConfigurableGroup>>

    sealed interface Effects {
        interface Platform : Effects
    }
}
