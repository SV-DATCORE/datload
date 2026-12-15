package com.svdatcore.datload.android.pages.onboarding.initialsetup

import com.svdatcore.datload.shared.settings.CommonSettings
import com.svdatcore.datload.shared.ui.configurable.ConfigurableGroup
import com.svdatcore.datload.shared.ui.theme.ThemeManager
import com.svdatcore.datload.shared.util.BaseComponent
import com.arkivanov.decompose.ComponentContext
import com.svdatcore.core.util.compose.localizationmanager.LanguageManager

class InitialSetupComponent(
    ctx: ComponentContext,
    private val languageManager: LanguageManager,
    private val themeManager: ThemeManager,
    private val onFinish: () -> Unit
) : BaseComponent(ctx) {
    val configurables = listOf(
            CommonSettings.languageConfig(languageManager, scope),
            CommonSettings.themeConfig(themeManager, scope),
        )

    fun onUserPressFinish() {
        onFinish()
    }
}
