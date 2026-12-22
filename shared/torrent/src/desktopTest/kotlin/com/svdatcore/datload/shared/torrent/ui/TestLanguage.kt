package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.util.compose.localizationmanager.LanguageManager
import com.svdatcore.core.util.compose.localizationmanager.LanguageSourceProvider
import com.svdatcore.core.util.compose.localizationmanager.LanguageStorage
import com.svdatcore.datload.resources.DatloadLanguageResources
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The texts of the app are loaded when it starts. A test that shows one needs them too, whatever runs before it.
 */
fun speak(language: String) = LanguageManager(
    object : LanguageStorage {
        override val selectedLanguage = MutableStateFlow<String?>(language)
    },
    LanguageSourceProvider(DatloadLanguageResources.defaultLanguageResource, DatloadLanguageResources.languages),
).boot()
