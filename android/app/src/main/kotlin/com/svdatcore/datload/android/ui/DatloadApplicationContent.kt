package com.svdatcore.datload.android.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.svdatcore.datload.android.ui.configurable.comon.CommonConfigurableRenderersForAndroid
import com.svdatcore.datload.android.ui.configurable.comon.ConfigurableRenderersForAndroid
import com.svdatcore.datload.android.util.AppInfo
import com.svdatcore.datload.shared.repository.BaseAppRepository
import com.svdatcore.datload.shared.storage.appsettings.BaseAppSettingsStorage
import com.svdatcore.datload.shared.ui.ProvideCommonSettings
import com.svdatcore.datload.shared.ui.ProvideSizeUnits
import com.svdatcore.datload.shared.ui.configurable.ConfigurableRendererRegistry
import com.svdatcore.datload.shared.ui.theme.DatloadTheme
import com.svdatcore.datload.shared.ui.theme.ThemeManager
import com.svdatcore.datload.shared.ui.widget.NotificationManager
import com.svdatcore.datload.shared.ui.widget.ProvideLanguageManager
import com.svdatcore.datload.shared.ui.widget.ProvideNotificationManager
import com.svdatcore.datload.shared.util.PopUpContainer
import com.svdatcore.datload.shared.util.ResponsiveBox
import com.svdatcore.datload.shared.util.ui.ProvideDebugInfo
import com.svdatcore.core.util.compose.IIconResolver
import com.svdatcore.core.util.compose.localizationmanager.LanguageManager
import kotlin.collections.component1
import kotlin.collections.component2

@Composable
fun DatloadApplicationContent(
    languageManager: LanguageManager,
    themeManager: ThemeManager,
    appSettingsStorage: BaseAppSettingsStorage,
    iconResolver: IIconResolver,
    appRepository: BaseAppRepository,
    notificationManager: NotificationManager,
    content: @Composable () -> Unit,
) {
    val configurableRendererRegistry = remember {
        ConfigurableRendererRegistry {
            listOf(
                CommonConfigurableRenderersForAndroid,
                ConfigurableRenderersForAndroid
            ).forEach {
                it.getAllRenderers().forEach { (key, renderer) ->
                    this.register(key, renderer)
                }
            }
        }
    }
    ProvideDebugInfo(AppInfo.isInDebugMode) {
        ProvideLanguageManager(languageManager) {
            ProvideCommonSettings(
                appSettings = appSettingsStorage,
                iconProvider = iconResolver,
                configurableRendererRegistry = configurableRendererRegistry,
            ) {
                ProvideNotificationManager(notificationManager) {
                    val myColors by themeManager.currentThemeColor.collectAsState()
                    val uiScale by appSettingsStorage.uiScale.collectAsState()
                    DatloadTheme(
                        myColors = myColors,
                        fontFamily = null,
                        uiScale = uiScale,
                    ) {
                        ResponsiveBox {
                            ProvideSizeUnits(
                                appRepository
                            ) {
                                PopUpContainer {
                                    content()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
