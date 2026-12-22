package com.svdatcore.datload.desktop.pages.zippreview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.v2.WindowBoundsProvider
import androidx.compose.ui.window.v2.WindowPositionProvider
import androidx.compose.ui.window.v2.WindowSizeProvider
import androidx.compose.ui.window.v2.rememberWindowState
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.core.util.desktop.screen.applyUiScale
import com.svdatcore.datload.desktop.AppComponent
import com.svdatcore.datload.desktop.window.custom.CustomWindow
import com.svdatcore.datload.desktop.window.custom.rememberWindowController
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.pages.zippreview.ZipPreviewComponent
import com.svdatcore.datload.shared.ui.widget.*
import com.svdatcore.datload.shared.util.LocalSizeUnit
import com.svdatcore.datload.shared.util.convertPositiveSizeToHumanReadable
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.rememberChild
import com.svdatcore.datload.shared.util.ui.MultiplatformVerticalScrollbar
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.theme.LocalUiScale
import com.svdatcore.datload.shared.util.ui.theme.myShapes
import com.svdatcore.datload.shared.util.ui.widget.MyIcon
import com.svdatcore.datload.shared.util.zip.ZipItem

@Composable
fun ZipPreviewWindow(appComponent: AppComponent) {
    val component = appComponent.tools.zipPreviewSlot.rememberChild() ?: return
    CustomWindow(
        state = rememberWindowState(
            initialBoundsProvider = WindowBoundsProvider(
                sizeProvider = WindowSizeProvider.Fixed(DpSize(560.dp, 480.dp).applyUiScale(LocalUiScale.current)),
                positionProvider = WindowPositionProvider.AlignedToScreenAvailableBounds(Alignment.Center)
            )
        ),
        onCloseRequest = component.onClose,
        // the "add download" window, which opens this one, is also always on top
        alwaysOnTop = true,
        windowController = rememberWindowController(title = myStringResource(Res.string.zip_preview)),
    ) {
        ZipPreviewPage(component, describeFailure = appComponent.tools::describeZipFailure)
    }
}

@Composable
private fun ZipPreviewPage(component: ZipPreviewComponent, describeFailure: (Throwable) -> StringSource) {
    val state by component.state.collectAsState()
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(component.request.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (val current = state) {
                ZipPreviewComponent.State.Loading -> LoadingIndicator(Modifier.size(32.dp))
                is ZipPreviewComponent.State.Failed -> ZipFailureMessage(
                    describeFailure(current.failure).rememberString(),
                    component::load,
                )

                is ZipPreviewComponent.State.Loaded -> ZipContent(component, current)
            }
        }
        ActionButton(myStringResource(Res.string.close), Modifier.align(Alignment.End), onClick = component.onClose)
    }
}

@Composable
private fun ZipFailureMessage(message: String, onRetry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = myColors.error)
        Spacer(Modifier.height(12.dp))
        ActionButton(myStringResource(Res.string.refresh), onClick = onRetry)
    }
}

@Composable
private fun ZipContent(component: ZipPreviewComponent, content: ZipPreviewComponent.State.Loaded) {
    val searched by component.searched.collectAsState()
    val files = remember(content, searched) {
        content.files.filter { it.path.contains(searched.trim(), ignoreCase = true) }
    }
    val size = convertPositiveSizeToHumanReadable(content.size, LocalSizeUnit.current).rememberString()
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            myStringResource(
                Res.string.zip_preview_summary,
                Res.string.zip_preview_summary_createArgs(count = "${content.files.size}", size = size),
            )
        )
        MyTextFieldWithIcons(
            text = searched,
            onTextChange = component::setSearched,
            placeholder = myStringResource(Res.string.search),
            modifier = Modifier.fillMaxWidth(),
            start = { MyTextFieldIcon(MyIcons.search) },
        )
        ZipItems(files, Modifier.weight(1f).fillMaxWidth())
    }
}

@Composable
private fun ZipItems(items: List<ZipItem>, modifier: Modifier) {
    val state = rememberLazyListState()
    Row(modifier.clip(myShapes.defaultRounded).background(myColors.surface / 0.5f)) {
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), state) {
            // the same path can be there twice, so it is not a key
            items(items) { ZipItemRow(it) }
        }
        MultiplatformVerticalScrollbar(rememberScrollbarAdapter(state), Modifier.fillMaxHeight())
    }
}

@Composable
private fun ZipItemRow(item: ZipItem) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.isEncrypted) {
            MyIcon(MyIcons.lock, myStringResource(Res.string.zip_preview_encrypted), Modifier.size(12.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(item.path, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(12.dp))
        Text(convertPositiveSizeToHumanReadable(item.size, LocalSizeUnit.current).rememberString(), maxLines = 1)
    }
}
