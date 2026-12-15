package com.svdatcore.datload.android

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.svdatcore.core.util.compose.LocalIconFromUriResolver
import com.svdatcore.core.util.compose.localizationmanager.LanguageManager
import com.svdatcore.core.util.compose.localizationmanager.LanguageSourceProvider
import com.svdatcore.core.util.compose.localizationmanager.LanguageStorage
import com.svdatcore.datload.resources.DatloadLanguageResources
import com.svdatcore.datload.shared.ui.theme.DatloadTheme
import com.svdatcore.datload.shared.ui.theme.DefaultThemes
import com.svdatcore.datload.shared.ui.widget.ProvideLanguageManager
import com.svdatcore.datload.shared.util.ResponsiveBox
import com.svdatcore.datload.shared.util.ui.MyColors
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Runs composables on the JVM, with the theme, icons and English texts of the app, but without starting the app. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class ComposeScreenTest {
    @get:Rule(order = 0)
    val testActivity = TestActivityRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    protected fun setScreen(
        colors: MyColors = DefaultThemes.datloadDark,
        language: String = "en_US",
        content: @Composable () -> Unit,
    ) {
        val languageManager = languageManager(language)
        compose.setContent {
            ProvideLanguageManager(languageManager) {
                CompositionLocalProvider(LocalIconFromUriResolver provides MyIcons) {
                    DatloadTheme(colors) {
                        ResponsiveBox { content() }
                    }
                }
            }
        }
    }

    private fun languageManager(language: String): LanguageManager {
        val storage = object : LanguageStorage {
            override val selectedLanguage = MutableStateFlow<String?>(language)
        }
        val languages = LanguageSourceProvider(
            defaultLanguageResource = DatloadLanguageResources.defaultLanguageResource,
            allLanguageResources = DatloadLanguageResources.languages,
        )
        return LanguageManager(storage, languages).apply { boot() }
    }
}

/** Declares the empty activity that hosts the tests, so that it stays out of the manifest of the app. */
class TestActivityRule : ExternalResource() {
    override fun before() {
        val context = RuntimeEnvironment.getApplication()
        shadowOf(context.packageManager)
            .addActivityIfNotPresent(ComponentName(context, ComponentActivity::class.java))
    }
}

const val PHONE = "w360dp-h740dp-xhdpi"
const val PHONE_LANDSCAPE = "w740dp-h360dp-land-xhdpi"
const val TABLET = "w1000dp-h700dp-land-xhdpi"
