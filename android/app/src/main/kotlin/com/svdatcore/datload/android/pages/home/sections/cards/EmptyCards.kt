package com.svdatcore.datload.android.pages.home.sections.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.widget.Text
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.theme.myShapes
import com.svdatcore.datload.shared.util.ui.theme.myTextSizes
import com.svdatcore.datload.shared.util.ui.widget.MyIcon

/** Explains how to start when there is no download at all, or only says that the filter found none. */
@Composable
internal fun EmptyCards(isFiltered: Boolean, contentPadding: PaddingValues) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .widthIn(max = 360.dp)
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isFiltered) {
                EmptyHint(myStringResource(Res.string.list_is_empty))
            } else {
                EmptyTile()
                Spacer(Modifier.height(16.dp))
                Text(
                    text = myStringResource(Res.string.home_cards_empty_title),
                    color = myColors.onBackground,
                    fontSize = myTextSizes.lg,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                EmptyHint(myStringResource(Res.string.home_cards_empty_hint))
            }
        }
    }
}

@Composable
private fun EmptyTile() {
    Box(
        Modifier
            .size(56.dp)
            .clip(myShapes.defaultRounded)
            .background(myColors.primary / 0.18f),
        contentAlignment = Alignment.Center,
    ) {
        MyIcon(
            icon = MyIcons.download,
            contentDescription = null,
            modifier = Modifier.size(26.dp),
            tint = if (myColors.isLight) myColors.primary else myColors.secondary,
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text = text,
        color = myColors.onBackground / 0.75f,
        fontSize = myTextSizes.base,
        textAlign = TextAlign.Center,
    )
}
