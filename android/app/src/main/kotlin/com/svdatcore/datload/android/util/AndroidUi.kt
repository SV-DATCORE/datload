package com.svdatcore.datload.android.util

import com.svdatcore.datload.shared.ui.theme.ThemeManager
import com.svdatcore.core.util.compose.localizationmanager.LanguageManager
import com.svdatcore.core.util.guardedEntry
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

object AndroidUi : KoinComponent {
    val themeManager: ThemeManager by inject()
    val languageManager: LanguageManager by inject()
    private var booted = guardedEntry()
    fun boot() {
        booted.action {
            themeManager.boot()
            languageManager.boot()
        }
    }
}
