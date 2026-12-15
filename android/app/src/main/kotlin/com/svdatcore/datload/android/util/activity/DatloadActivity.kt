package com.svdatcore.datload.android.util.activity

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowInsetsControllerCompat
import com.svdatcore.datload.android.storage.AndroidOnBoardingStorage
import com.svdatcore.datload.android.storage.HomePageStorage
import com.svdatcore.datload.android.ui.DatloadApplicationContent
import com.svdatcore.datload.android.util.DatloadAppManager
import com.svdatcore.datload.android.util.AndroidUi
import com.svdatcore.datload.shared.repository.BaseAppRepository
import com.svdatcore.datload.shared.storage.appsettings.BaseAppSettingsStorage
import com.svdatcore.datload.shared.ui.theme.ThemeManager
import com.svdatcore.datload.shared.ui.widget.NotificationManager
import com.svdatcore.datload.shared.util.perhostsettings.PerHostSettingsManager
import com.svdatcore.datload.shared.util.ui.MyColors
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.retainedComponent
import com.svdatcore.core.util.compose.IIconResolver
import com.svdatcore.core.util.compose.localizationmanager.LanguageManager
import kotlinx.coroutines.CoroutineScope
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.getValue

abstract class DatloadActivity : ComponentActivity(), KoinComponent {
    val languageManager: LanguageManager by inject()
    val themeManager: ThemeManager by inject()
    val appSettingsStorage: BaseAppSettingsStorage by inject()
    val iconResolver: IIconResolver by inject()
    val appRepository: BaseAppRepository by inject()
    val notificationManager: NotificationManager by inject()
    val applicationScope: CoroutineScope by inject()
    val perHostSettingsManager: PerHostSettingsManager by inject()
    val datloadAppManager: DatloadAppManager by inject()
    val onBoardingStorage: AndroidOnBoardingStorage by inject()
    val homePageStorage: HomePageStorage by inject()

    open fun handleIntent(intent: Intent) {}

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidUi.boot()
        val isLight = themeManager.currentThemeColor.value.isLight
        val transparent = Color.Transparent.toArgb()
        val systemBarStyle = if (isLight) {
            SystemBarStyle.light(transparent, transparent)
        } else {
            SystemBarStyle.dark(transparent)
        }
        enableEdgeToEdge(
            statusBarStyle = systemBarStyle,
            navigationBarStyle = systemBarStyle,
        )
        if (savedInstanceState == null) {
            handleIntent(intent)
        }
    }

    override fun onStart() {
        super.onStart()
        datloadAppManager.bootDownloadSystemAndService()
    }

    @Composable
    private fun UpdateSystemBarColors(
        myColors: MyColors,
    ) {
        val window = window
        val isLight = myColors.isLight
        LaunchedEffect(isLight) {
            val windowInsetsController = WindowInsetsControllerCompat(window, window.decorView)
            windowInsetsController.isAppearanceLightStatusBars = isLight
            windowInsetsController.isAppearanceLightNavigationBars = isLight
        }
    }

    fun setDatloadContent(
        content: @Composable () -> Unit,
    ) {
        setContent {
            val theme by themeManager.currentThemeColor.collectAsState()
            UpdateSystemBarColors(theme)
            DatloadApplicationContent(
                languageManager = languageManager,
                themeManager = themeManager,
                appSettingsStorage = appSettingsStorage,
                iconResolver = iconResolver,
                appRepository = appRepository,
                notificationManager = notificationManager,
                content = content,
            )
        }
    }

    fun <T> myRetainedComponent(factory: RetainedComponentContainer<T>.(ComponentContext) -> T): RetainedComponentContainer<T> {
        return retainedComponent { RetainedComponentContainer(it, factory) }
            .reinitialize(this)
    }
}


