package com.svdatcore.datload.android.pages.home.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.datload.android.pages.home.sections.cards.errorText
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.widget.ActionButton
import com.svdatcore.datload.shared.ui.widget.MyTextField
import com.svdatcore.datload.shared.ui.widget.Text
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.theme.myShapes
import com.svdatcore.datload.shared.util.ui.theme.mySpacings
import com.svdatcore.datload.shared.util.ui.theme.myTextSizes
import com.svdatcore.datload.shared.util.ui.widget.MyIcon
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** Below this width, the button keeps its icon only so that the link stays readable. */
private val minWidthForButtonLabel = 320.dp

/** A second tap this soon after a link was accepted is a double tap, not a wish to submit the now empty bar. */
private val doubleTapWindow = 1.seconds

/**
 * The "paste a link" bar at the top of the home screen.
 * The button, or Go on the keyboard, hands the text to [onSubmit], which returns false when it found no link in it.
 * The text is then kept so that it can be corrected, otherwise the bar is ready for the next link.
 */
@Composable
fun HomeLinkBar(onSubmit: (String) -> Boolean, modifier: Modifier = Modifier) {
    var text by rememberSaveable { mutableStateOf("") }
    var isRejected by rememberSaveable { mutableStateOf(false) }
    var acceptedAt by remember { mutableStateOf<TimeMark?>(null) }
    val focusManager = LocalFocusManager.current
    val submit = {
        val isDoubleTap = text.isBlank() && acceptedAt?.let { it.elapsedNow() < doubleTapWindow } == true
        if (!isDoubleTap) {
            isRejected = !onSubmit(text.trim())
            if (!isRejected) {
                text = ""
                acceptedAt = TimeSource.Monotonic.markNow()
                focusManager.clearFocus()
            }
        }
    }
    Column(modifier) {
        BoxWithConstraints {
            val hasLabel = maxWidth >= minWidthForButtonLabel * LocalDensity.current.fontScale
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinkField(
                    text = text,
                    onTextChange = {
                        text = it
                        isRejected = false
                    },
                    onGo = submit,
                    isRejected = isRejected,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                if (hasLabel) LabelledSubmitButton(submit) else IconSubmitButton(submit)
            }
        }
        if (isRejected) RejectedLinkMessage()
    }
}

@Composable
private fun LinkField(
    text: String,
    onTextChange: (String) -> Unit,
    onGo: () -> Unit,
    isRejected: Boolean,
    modifier: Modifier,
) {
    MyTextField(
        text = text,
        onTextChange = onTextChange,
        placeholder = myStringResource(Res.string.home_link_bar_placeholder_touch),
        modifier = modifier,
        focusedBorderColor = if (isRejected) myColors.error else myColors.primary,
        borderColor = if (isRejected) myColors.error else myColors.onBackground / 0.1f,
        textPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        start = {
            MyIcon(
                icon = MyIcons.link,
                contentDescription = null,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .size(18.dp),
                tint = myColors.onSurface / 0.6f,
            )
        },
    )
}

@Composable
private fun LabelledSubmitButton(onClick: () -> Unit) {
    ActionButton(
        text = myStringResource(Res.string.home_link_bar_submit),
        onClick = onClick,
        backgroundColor = SolidColor(myColors.primary),
        borderColor = SolidColor(myColors.primary),
        contentColor = myColors.onPrimary,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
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

@Composable
private fun IconSubmitButton(onClick: () -> Unit) {
    MyIcon(
        icon = MyIcons.download,
        contentDescription = myStringResource(Res.string.home_link_bar_submit),
        modifier = Modifier
            .clip(myShapes.defaultRounded)
            .background(myColors.primary)
            .clickable(role = Role.Button, onClick = onClick)
            .size(mySpacings.thumbSize)
            .padding(14.dp),
        tint = myColors.onPrimary,
    )
}

@Composable
private fun RejectedLinkMessage() {
    Text(
        text = myStringResource(Res.string.invalid_url),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = myColors.errorText,
        fontSize = myTextSizes.sm,
    )
}
