package com.svdatcore.datload.android.pages.home.sections

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.svdatcore.datload.android.ComposeScreenTest
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.Test

private const val LINK = "https://site.example/film.mkv"

class HomeLinkBarTest : ComposeScreenTest() {
    private val submitted = mutableListOf<String>()
    private val field get() = compose.onNode(hasSetTextAction())

    private fun showBar(accepts: Boolean = true, modifier: Modifier = Modifier) = setScreen {
        HomeLinkBar(
            onSubmit = {
                submitted += it
                accepts
            },
            modifier = modifier,
        )
    }

    @Test
    fun `the button hands over the link and empties the bar`() {
        showBar()

        field.performTextInput("  $LINK ")
        compose.onNodeWithText("Download").performClick()

        submitted shouldContainExactly listOf(LINK)
        compose.onNodeWithText("Paste a link here").assertIsDisplayed()
    }

    @Test
    fun `a double tap on the button counts once`() {
        showBar()
        field.performTextInput(LINK)

        compose.onNodeWithText("Download").performTouchInput {
            click()
            advanceEventTime(100)
            click()
        }

        submitted shouldContainExactly listOf(LINK)
    }

    @Test
    fun `Go on the keyboard does the same as the button`() {
        showBar()

        field.performTextInput(LINK)
        field.performImeAction()

        submitted shouldContainExactly listOf(LINK)
    }

    @Test
    fun `a text without link stays in the bar with an explanation`() {
        showBar(accepts = false)

        field.performTextInput("hello")
        compose.onNodeWithText("Download").performClick()

        compose.onNodeWithText("Invalid URL").assertIsDisplayed()
        field.assertTextContains("hello")
    }

    @Test
    fun `the explanation leaves as soon as the text is corrected`() {
        showBar(accepts = false)
        field.performTextInput("hello")
        compose.onNodeWithText("Download").performClick()

        field.performTextInput("!")

        compose.onNodeWithText("Invalid URL").assertDoesNotExist()
    }

    @Test
    fun `the button of a narrow bar is an icon that keeps its name`() {
        showBar(modifier = Modifier.width(260.dp))

        compose.onNodeWithText("Download").assertDoesNotExist()
        compose.onNodeWithContentDescription("Download").performClick()

        submitted shouldContainExactly listOf("")
    }
}
