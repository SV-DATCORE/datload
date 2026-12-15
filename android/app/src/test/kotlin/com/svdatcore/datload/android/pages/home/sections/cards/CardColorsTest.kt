package com.svdatcore.datload.android.pages.home.sections.cards

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.svdatcore.datload.shared.pages.home.DownloadKind
import com.svdatcore.datload.shared.ui.theme.DefaultThemes
import io.kotest.assertions.withClue
import io.kotest.matchers.floats.shouldBeGreaterThanOrEqual
import org.junit.Test

private const val READABLE_TEXT = 4.5f
private const val VISIBLE_ICON = 3f

class CardColorsTest {
    private val themes = listOf(DefaultThemes.datloadDark, DefaultThemes.datloadLight)

    @Test
    fun `the text of a card stays readable in the dark and light themes`() {
        themes.forEach { theme ->
            withClue(theme.name) {
                contrast(theme.onSurface, theme.surface) shouldBeGreaterThanOrEqual READABLE_TEXT
                contrast(theme.cardSecondaryText, theme.surface) shouldBeGreaterThanOrEqual READABLE_TEXT
                contrast(theme.errorText, theme.surface) shouldBeGreaterThanOrEqual READABLE_TEXT
            }
        }
    }

    @Test
    fun `the icon of every kind of file is visible on its tile`() {
        DownloadKind.entries.forEach { kind ->
            withClue(kind) {
                contrast(cardThumbnailIcon, kind.color) shouldBeGreaterThanOrEqual VISIBLE_ICON
            }
        }
    }

    private fun contrast(foreground: Color, background: Color): Float {
        val first = foreground.compositeOver(background).luminance()
        val second = background.luminance()
        return (maxOf(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
    }
}
