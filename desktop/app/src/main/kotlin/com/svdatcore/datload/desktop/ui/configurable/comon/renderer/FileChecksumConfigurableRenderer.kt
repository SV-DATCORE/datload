package com.svdatcore.datload.desktop.ui.configurable.comon.renderer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.desktop.ui.configurable.ConfigTemplate
import com.svdatcore.datload.shared.ui.configurable.ConfigurableRenderer
import com.svdatcore.datload.shared.ui.configurable.RenderSpinner
import com.svdatcore.datload.desktop.ui.configurable.TitleAndDescription
import com.svdatcore.datload.shared.ui.configurable.ConfigurableUiProps
import com.svdatcore.datload.shared.ui.configurable.isConfigEnabled
import com.svdatcore.datload.shared.ui.configurable.item.FileChecksumConfigurable
import com.svdatcore.datload.shared.ui.configurable.item.withEditedText
import com.svdatcore.datload.shared.ui.configurable.item.withPastedText
import com.svdatcore.datload.shared.ui.widget.CheckBox
import com.svdatcore.datload.shared.ui.widget.MyTextField
import com.svdatcore.datload.shared.ui.widget.MyTextFieldIcon
import com.svdatcore.datload.shared.ui.widget.Text
import com.svdatcore.datload.shared.util.ClipboardUtil
import com.svdatcore.datload.shared.util.FileChecksum
import com.svdatcore.datload.shared.util.FileChecksumAlgorithm
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.core.util.compose.resources.myStringResource

object FileChecksumConfigurableRenderer : ConfigurableRenderer<FileChecksumConfigurable> {
    @Composable
    override fun RenderConfigurable(configurable: FileChecksumConfigurable, configurableUiProps: ConfigurableUiProps) {
        RenderFileChecksumConfig(configurable, configurableUiProps)
    }

    @Composable
    private fun RenderFileChecksumConfig(cfg: FileChecksumConfigurable, configurableUiProps: ConfigurableUiProps) {
        val value by cfg.stateFlow.collectAsState()
        val setValue = cfg::set

        val enabled = isConfigEnabled()
        val hasFileChecksum = value != null
        ConfigTemplate(
            configurableUiProps.modifier.padding(configurableUiProps.itemPaddingValues),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TitleAndDescription(cfg)
                }
            },
            nestedContent = {
                Column(Modifier.align(Alignment.End)) {
                    AnimatedVisibility(
                        hasFileChecksum,
                    ) {
                        value?.let { value ->
                            Row(
                                Modifier
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RenderSpinner(
                                    possibleValues = FileChecksumAlgorithm
                                        .all()
                                        .map { it.algorithm },
                                    value = value.algorithm,
                                    modifier = Modifier.Companion,
                                    enabled = enabled,
                                    onSelect = {
                                        setValue(value.copy(algorithm = it))
                                    }
                                ) {
                                    Text(it)
                                }
                                Text(":", Modifier.padding(horizontal = 4.dp))
                                MyTextField(
                                    text = value.value,
                                    onTextChange = {
                                        setValue(value.withEditedText(it))
                                    },
                                    shape = RectangleShape,
                                    textPadding = PaddingValues(4.dp),
                                    enabled = enabled,
                                    modifier = Modifier.weight(1f),
                                    placeholder = myStringResource(Res.string.file_checksum),
                                    end = {
                                        MyTextFieldIcon(
                                            MyIcons.paste,
                                            enabled = enabled,
                                            contentDescription = myStringResource(Res.string.paste),
                                        ) {
                                            ClipboardUtil.read()?.let { setValue(value.withPastedText(it)) }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            },
            value = {
                CheckBox(
                    value = hasFileChecksum,
                    enabled = enabled,
                    onValueChange = {
                        if (it) {
                            setValue(
                                FileChecksum(
                                    FileChecksumAlgorithm.default().algorithm,
                                    "",
                                )
                            )
                        } else {
                            setValue(null)
                        }
                    })
            }
        )
    }
}
