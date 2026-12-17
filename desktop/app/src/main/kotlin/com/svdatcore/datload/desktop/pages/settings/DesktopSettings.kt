package com.svdatcore.datload.desktop.pages.settings

import com.svdatcore.datload.desktop.deeplink.DeepLinkRegistration
import com.svdatcore.datload.desktop.storage.AppSettingsStorage
import com.svdatcore.datload.desktop.ui.configurable.platform.item.FontConfigurable
import com.svdatcore.datload.desktop.utils.renderapi.CustomRenderApi
import com.svdatcore.datload.desktop.utils.renderapi.RenderApi
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.repository.BaseAppRepository
import com.svdatcore.datload.shared.ui.configurable.Configurable
import com.svdatcore.datload.shared.ui.configurable.item.BooleanConfigurable
import com.svdatcore.datload.shared.ui.configurable.item.ClickableConfigurable
import com.svdatcore.datload.shared.ui.configurable.item.EnumConfigurable
import com.svdatcore.datload.shared.util.extractors.linkextractor.AppDeepLink
import com.svdatcore.datload.shared.util.asToggledStringSource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs
import com.svdatcore.core.util.flow.createMutableStateFlowFromStateFlow
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isMac
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object DesktopSettings {
    fun mergeTopBarWithTitleBarConfig(appSettings: AppSettingsStorage): BooleanConfigurable {
        return BooleanConfigurable(
            title = Res.string.settings_compact_top_bar.asStringSource(),
            description = Res.string.settings_compact_top_bar_description.asStringSource(),
            backedBy = appSettings.mergeTopBarWithTitleBar,
            describe = {
                it.asToggledStringSource()
            },
        )
    }

    fun useNativeMenuBarConfig(appSettings: AppSettingsStorage): BooleanConfigurable? {
        if (Platform.isMac().not()) return null
        return BooleanConfigurable(
            title = Res.string.settings_use_native_menu_bar.asStringSource(),
            description = Res.string.settings_use_native_menu_bar_description.asStringSource(),
            backedBy = appSettings.useNativeMenuBar,
            describe = {
                it.asToggledStringSource()
            },
        )
    }

    fun useSystemTray(appSettings: AppSettingsStorage): BooleanConfigurable {
        return BooleanConfigurable(
            title = Res.string.settings_use_system_tray.asStringSource(),
            description = Res.string.settings_use_system_tray_description.asStringSource(),
            backedBy = appSettings.useSystemTray,
            describe = {
                it.asToggledStringSource()
            },
        )
    }

    fun fontConfig(
        fontManager: FontManager,
        scope: CoroutineScope,
    ): FontConfigurable {
        return FontConfigurable(
            title = Res.string.settings_font.asStringSource(),
            description = Res.string.settings_font_description.asStringSource(),
            backedBy = createMutableStateFlowFromStateFlow(
                flow = fontManager.currentFontInfo,
                updater = { font ->
                    fontManager.setFont(font.id)
                },
                scope = scope,
            ),
            possibleValues = fontManager.selectableFonts.value,
            describe = {
                it.name
            }
        )
    }

    fun renderApi(
        customRenderApi: CustomRenderApi,
    ): EnumConfigurable<RenderApi?> {
        return EnumConfigurable(
            title = "Render API".asStringSource(),
            description = "Configures the Render API backend used by the application. A restart is required for the change to take effect.".asStringSource(),
            backedBy = customRenderApi.data,
            possibleValues = buildList {
                add(null)
                addAll(customRenderApi.getSupportedRenderApiForThisPlatform())
            },
            itemTitle = {
                it?.prettyName?.asStringSource()?: Res.string.default.asStringSource()
            }
        )
    }

    private const val openedLinks = "${AppDeepLink.scheme}://, magnet:, .torrent"

    fun registerDeeplink(): ClickableConfigurable {
        return ClickableConfigurable(
            title = Res.string.register_deeplink.asStringSource(),
            description = Res.string.register_deeplink_description.asStringSourceWithARgs(
                Res.string.register_deeplink_description_createArgs(
                    scheme = openedLinks
                )
            ),
            onClick = DeepLinkRegistration::register,
            enabled = MutableStateFlow(DeepLinkRegistration.canBeRegistered()),
        )
    }

    fun unregisterDeeplink(): ClickableConfigurable {
        return ClickableConfigurable(
            title = Res.string.unregister_deeplink.asStringSource(),
            description = Res.string.unregister_deeplink_description.asStringSourceWithARgs(
                Res.string.unregister_deeplink_description_createArgs(
                    scheme = openedLinks
                )
            ),
            onClick = DeepLinkRegistration::unregister,
            enabled = MutableStateFlow(DeepLinkRegistration.canBeRegistered())
        )
    }
}
