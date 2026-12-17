package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.util.compose.localizationmanager.LanguageManager
import com.svdatcore.core.util.compose.localizationmanager.LanguageSourceProvider
import com.svdatcore.core.util.compose.localizationmanager.LanguageStorage
import com.svdatcore.datload.resources.DatloadLanguageResources
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeUnique
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotBeBlank
import io.kotest.matchers.string.shouldNotContain
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow

class TorrentDownloadErrorMapperTest : FunSpec({
    fun speak(language: String) = LanguageManager(
        object : LanguageStorage {
            override val selectedLanguage = MutableStateFlow<String?>(language)
        },
        LanguageSourceProvider(DatloadLanguageResources.defaultLanguageResource, DatloadLanguageResources.languages),
    ).boot()

    test("every failure is explained in the language of the user") {
        listOf("en_US", "fr_FR").forEach { language ->
            speak(language)
            val titles = TorrentFailure.entries.map { failure ->
                val reason = TorrentDownloadErrorMapper.getReason(TorrentException(failure, "detail"))
                listOf(reason.title, reason.description, reason.suggestion).forEach {
                    it.shouldNotBeBlank()
                    it shouldNotContain "torrent_error"
                    it shouldNotContain "{{"
                }
                reason.title
            }
            titles.shouldBeUnique()
        }
    }

    test("shows what the engine said when the app does not know better") {
        speak("fr_FR")
        listOf(TorrentFailure.UNKNOWN, TorrentFailure.DISK_ERROR).forEach { failure ->
            val reason = TorrentDownloadErrorMapper.getReason(TorrentException(failure, "code 5"))
            reason.description shouldContain "code 5"
        }
    }

    test("leaves the other errors to the application") {
        TorrentDownloadErrorMapper.accept(TorrentException(TorrentFailure.NO_PEERS, "")) shouldBe true
        TorrentDownloadErrorMapper.accept(IOException()) shouldBe false
    }
})
