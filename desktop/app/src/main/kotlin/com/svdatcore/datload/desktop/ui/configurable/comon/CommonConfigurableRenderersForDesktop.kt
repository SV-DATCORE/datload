package com.svdatcore.datload.desktop.ui.configurable.comon

import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.BooleanConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.DayOfWeekConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.DnsConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.EnumConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.FileChecksumConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.FloatConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.FolderConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.IntConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.LongConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.ClickableConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.ToggleableSpeedLimitConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.StringConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.ThemeConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.TimeConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.ProxyConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.SoundConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.SizeConfigurableRenderer
import com.svdatcore.datload.shared.ui.configurable.CommonConfigurableRenderers

val CommonConfigurableRenderersForDesktop = CommonConfigurableRenderers(
    booleanConfigurableRenderer = BooleanConfigurableRenderer,
    dayOfWeekConfigurableRenderer = DayOfWeekConfigurableRenderer,
    fileChecksumConfigurableRenderer = FileChecksumConfigurableRenderer,
    floatConfigurableRenderer = FloatConfigurableRenderer,
    folderConfigurableRenderer = FolderConfigurableRenderer,
    intConfigurableRenderer = IntConfigurableRenderer,
    longConfigurableRenderer = LongConfigurableRenderer,
    clickableConfigurableRenderer = ClickableConfigurableRenderer,
    enumConfigurableRenderer = EnumConfigurableRenderer,
    sizeConfigurableRenderer = SizeConfigurableRenderer,
    toggleableSpeedLimitConfigurableRenderer = ToggleableSpeedLimitConfigurableRenderer,
    stringConfigurableRenderer = StringConfigurableRenderer,
    themeConfigurableRenderer = ThemeConfigurableRenderer,
    timeConfigurableRenderer = TimeConfigurableRenderer,
    proxyConfigurableRenderer = ProxyConfigurableRenderer,
    dnsConfigurableRenderer = DnsConfigurableRenderer,
    soundConfigurableRenderer = SoundConfigurableRenderer,
)
