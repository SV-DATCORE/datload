package com.svdatcore.datload.shared.resources

import com.svdatcore.core.resources.contracts.MyLanguageResource
import com.svdatcore.datload.resources.DatloadLanguageResources
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import java.util.Properties

class TranslationVariablesTest : FunSpec({
    // also finds the ones which the app can't replace, like {}, {{{count}} or {{finished Count}}
    val variable = Regex("\\{+[^{}]*}+")

    suspend fun textsOf(language: MyLanguageResource): Map<String, String> {
        val properties = Properties().apply { load(language.getData().inputStream().reader()) }
        return properties.stringPropertyNames().associateWith(properties::getProperty)
    }

    test("the texts of each language have the variables of the English ones") {
        val expected = textsOf(DatloadLanguageResources.defaultLanguageResource)
            .mapValues { (_, text) -> variable.findAll(text).map { it.value }.toSet() }
        DatloadLanguageResources.languages.shouldNotBeEmpty().forEach { language ->
            val different = textsOf(language).filter { (key, text) ->
                expected[key]?.let { it != variable.findAll(text).map { found -> found.value }.toSet() } == true
            }
            withClue(language) { different shouldBe emptyMap() }
        }
    }
})
