package com.svdatcore.datload.desktop.pages.home.sections

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.widget.ActionButton
import com.svdatcore.datload.shared.ui.widget.MyTextField
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.widget.MyIcon

/**
 * The big "paste a link" bar at the top of the Datload home screen.
 * Enter or the Download button hands the typed text to [onSubmit], then clears the field.
 * An empty or link-less text is still submitted: the caller decides what to do with it.
 */
@Composable
fun HomeLinkBar(
    onSubmit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember { mutableStateOf("") }
    val submit = {
        onSubmit(text.trim())
        text = ""
    }
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MyTextField(
            text = text,
            onTextChange = { text = it },
            placeholder = myStringResource(Res.string.home_link_bar_placeholder),
            modifier = Modifier
                .weight(1f)
                .onPreviewKeyEvent { event ->
                    val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
                    if (isEnter && event.type == KeyEventType.KeyDown) {
                        submit()
                        true
                    } else {
                        false
                    }
                },
            textPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
            start = {
                MyIcon(
                    icon = MyIcons.link,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .size(16.dp),
                    tint = myColors.onSurface / 0.6f,
                )
            },
        )
        Spacer(Modifier.width(8.dp))
        ActionButton(
            text = myStringResource(Res.string.home_link_bar_submit),
            onClick = submit,
            backgroundColor = SolidColor(myColors.primary),
            borderColor = SolidColor(myColors.primary),
            contentColor = myColors.onPrimary,
            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 18.dp),
            start = {
                MyIcon(
                    icon = MyIcons.download,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = myColors.onPrimary,
                )
                Spacer(Modifier.width(8.dp))
            },
        )
    }
}
