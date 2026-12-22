package com.svdatcore.datload.shared.util.downloaderror

import com.svdatcore.core.downloader.connection.proxy.ProxyScriptException
import com.svdatcore.core.downloader.exception.TooManyErrorException
import com.svdatcore.core.util.compose.localizationmanager.LanguageManager
import com.svdatcore.core.util.compose.localizationmanager.LanguageSourceProvider
import com.svdatcore.core.util.compose.localizationmanager.LanguageStorage
import com.svdatcore.datload.resources.DatloadLanguageResources
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.MutableStateFlow

class ProxyScriptDownloadErrorMapperTest : FunSpec({
    fun titleIn(language: String): String {
        LanguageManager(
            object : LanguageStorage {
                override val selectedLanguage = MutableStateFlow<String?>(language)
            },
            LanguageSourceProvider(DatloadLanguageResources.defaultLanguageResource, DatloadLanguageResources.languages),
        ).boot()
        return DownloadErrorMapperRegistryFactory().createRegistry()
            .getReason(TooManyErrorException(ProxyScriptException()))
            .shouldNotBeNull()
            .title
    }

    test("a script of a proxy which can't be read is explained in the language of the user") {
        titleIn("en_US") shouldBe "The proxy can't be found"
        titleIn("fr_FR") shouldBe "Proxy introuvable"
    }
})
