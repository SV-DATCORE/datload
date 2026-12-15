package com.svdatcore.datload.desktop.ui.configurable.comon.renderer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import com.svdatcore.datload.desktop.ui.configurable.ConfigTemplate
import com.svdatcore.datload.shared.ui.configurable.ConfigurableRenderer
import com.svdatcore.datload.desktop.ui.configurable.TitleAndDescription
import com.svdatcore.datload.shared.ui.configurable.ConfigurableUiProps
import com.svdatcore.datload.shared.ui.configurable.isConfigEnabled
import com.svdatcore.datload.shared.ui.configurable.item.ClickableConfigurable
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.theme.mySpacings
import com.svdatcore.datload.shared.util.ui.widget.MyIcon
import com.svdatcore.core.util.compose.modifiers.autoMirror
import com.svdatcore.core.util.ifThen

object ClickableConfigurableRenderer : ConfigurableRenderer<ClickableConfigurable> {
    @Composable
    override fun RenderConfigurable(
        configurable: ClickableConfigurable,
        configurableUiProps: ConfigurableUiProps
    ) {
        RenderClickableConfigurable(
            cfg = configurable,
            configurableUiProps = configurableUiProps,
            onRequestOpenConfigWindow = configurable.onClick,
        )
    }

    @Composable
    private fun RenderClickableConfigurable(
        cfg: ClickableConfigurable,
        configurableUiProps: ConfigurableUiProps,
        onRequestOpenConfigWindow: () -> Unit
    ) {
        val enabled = isConfigEnabled()
        ConfigTemplate(
            modifier = configurableUiProps.modifier
                .clickable(enabled = enabled, onClick = onRequestOpenConfigWindow)
                .padding(configurableUiProps.itemPaddingValues),
            title = {
                TitleAndDescription(cfg)
            },
            value = {
                MyIcon(
                    icon = MyIcons.next,
                    contentDescription = null,
                    modifier = Modifier
                        .ifThen(!enabled) {
                            alpha(0.5f)
                        }
                        .size(mySpacings.iconSize)
                        .autoMirror(),
                )
            },
        )
    }

}
