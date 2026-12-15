package com.svdatcore.datload.desktop.ui.configurable.platform

import com.svdatcore.datload.desktop.ui.configurable.platform.item.FontConfigurable
import com.svdatcore.datload.shared.ui.configurable.item.ProxyConfigurable
import com.svdatcore.datload.desktop.ui.configurable.platform.renderer.FontConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.comon.renderer.ProxyConfigurableRenderer
import com.svdatcore.datload.shared.ui.configurable.Configurable
import com.svdatcore.datload.shared.ui.configurable.ConfigurableRenderer
import com.svdatcore.datload.shared.ui.configurable.ContainsConfigurableRenderers

data class DesktopConfigurableRenderers(
    val fontConfigurableRenderer: ConfigurableRenderer<FontConfigurable>,
) : ContainsConfigurableRenderers {
    override fun getAllRenderers(): Map<Configurable.Key, ConfigurableRenderer<*>> {
        return mapOf(
            FontConfigurable.Key to fontConfigurableRenderer,
        )
    }
}

val PlatformConfigurableRenderersForDesktop = DesktopConfigurableRenderers(
    fontConfigurableRenderer = FontConfigurableRenderer,
)
