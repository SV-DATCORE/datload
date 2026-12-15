package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.util.compose.localizationmanager.LanguageManager
import com.svdatcore.core.util.compose.localizationmanager.LanguageSourceProvider
import com.svdatcore.core.util.compose.localizationmanager.LanguageStorage
import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import com.svdatcore.datload.resources.DatloadLanguageResources
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeUnique
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotBeBlank
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException

class YouTubeDownloadErrorMapperTest : FunSpec({
    fun speak(language: String) = LanguageManager(
        object : LanguageStorage {
            override val selectedLanguage = MutableStateFlow<String?>(language)
        },
        LanguageSourceProvider(DatloadLanguageResources.defaultLanguageResource, DatloadLanguageResources.languages),
    ).boot()

    test("every refusal is explained in the language of the user") {
        listOf("en_US", "fr_FR").forEach { language ->
            speak(language)
            val titles = YouTubeFailure.entries.map { failure ->
                val reason = YouTubeDownloadErrorMapper.getReason(YouTubeException(failure, "HTTP 500"))
                listOf(reason.title, reason.description, reason.suggestion).forEach {
                    it.shouldNotBeBlank()
                    it shouldNotContain "youtube_error"
                    it shouldNotContain "{{"
                }
                reason.title
            }
            titles.shouldBeUnique()
        }
    }

    test("an unknown refusal shows what YouTube said") {
        speak("fr_FR")
        val reason = YouTubeDownloadErrorMapper.getReason(YouTubeException(YouTubeFailure.UNKNOWN, "HTTP 500"))
        reason.description shouldContain "HTTP 500"
    }

    test("leaves the other errors to the application") {
        YouTubeDownloadErrorMapper.accept(YouTubeException(YouTubeFailure.PRIVATE, "")) shouldBe true
        YouTubeDownloadErrorMapper.accept(IOException()) shouldBe false
    }
})
