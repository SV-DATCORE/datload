package com.svdatcore.datload.desktop.pages.browserextension

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.v2.WindowBoundsProvider
import androidx.compose.ui.window.v2.WindowPositionProvider
import androidx.compose.ui.window.v2.WindowSizeProvider
import androidx.compose.ui.window.v2.rememberWindowState
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.core.util.desktop.screen.applyUiScale
import com.svdatcore.datload.desktop.AppComponent
import com.svdatcore.datload.desktop.browserextension.BrowserExtension
import com.svdatcore.datload.desktop.browserextension.ExtensionBrowser
import com.svdatcore.datload.desktop.window.Browser
import com.svdatcore.datload.desktop.window.custom.CustomWindow
import com.svdatcore.datload.desktop.window.custom.WindowIcon
import com.svdatcore.datload.desktop.window.custom.rememberWindowController
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.widget.ActionButton
import com.svdatcore.datload.shared.ui.widget.ActionContainer
import com.svdatcore.datload.shared.ui.widget.Text
import com.svdatcore.datload.shared.util.ClipboardUtil
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.getIcon
import com.svdatcore.datload.shared.util.getName
import com.svdatcore.datload.shared.util.ui.WithContentAlpha
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.theme.LocalUiScale
import com.svdatcore.datload.shared.util.ui.theme.myShapes
import com.svdatcore.datload.shared.util.ui.theme.myTextSizes
import com.svdatcore.datload.shared.util.ui.widget.MyIcon

@Composable
fun ShowBrowserExtensionGuide(appComponent: AppComponent) {
    if (!appComponent.showBrowserExtensionGuide.collectAsState().value) {
        return
    }
    CustomWindow(
        resizable = false,
        onRequestToggleMaximize = null,
        alwaysOnTop = false,
        onRequestMinimize = null,
        state = rememberWindowState(
            initialBoundsProvider = WindowBoundsProvider(
                sizeProvider = WindowSizeProvider.Fixed(
                    DpSize(600.dp, 460.dp).applyUiScale(LocalUiScale.current)
                ),
                positionProvider = WindowPositionProvider.AlignedToScreenAvailableBounds(Alignment.Center)
            ),
        ),
        onCloseRequest = appComponent::closeBrowserExtensionGuide,
        windowController = rememberWindowController(
            title = myStringResource(Res.string.browser_extension_guide_title),
        ),
    ) {
        WindowIcon(MyIcons.browserIntegration)
        BrowserExtensionGuide(
            extension = appComponent.browserExtension,
            onClose = appComponent::closeBrowserExtensionGuide,
        )
    }
}

@Composable
private fun BrowserExtensionGuide(
    extension: BrowserExtension,
    onClose: () -> Unit,
) {
    Column {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(myStringResource(Res.string.browser_extension_guide_intro), fontSize = myTextSizes.base)
            OpenBrowserStep(remember { extension.getBrowsersToAddByHand() })
            Step(2, myStringResource(Res.string.browser_extension_guide_developer_mode))
            Step(3, myStringResource(Res.string.browser_extension_guide_load_folder)) {
                FolderPath(extension.directory.path)
            }
            WithContentAlpha(0.75f) {
                Text(myStringResource(Res.string.browser_extension_guide_updates), fontSize = myTextSizes.base)
            }
        }
        ActionContainer(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                ActionButton(myStringResource(Res.string.done), onClick = onClose)
            }
        }
    }
}

@Composable
private fun OpenBrowserStep(browsers: List<ExtensionBrowser>) {
    if (browsers.isEmpty()) {
        Step(1, myStringResource(Res.string.browser_extension_guide_no_browser))
        return
    }
    var copiedAddress by remember { mutableStateOf<String?>(null) }
    Step(1, myStringResource(Res.string.browser_extension_guide_open_browser)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (browser in browsers) {
                ActionButton(
                    text = browser.type.getName(),
                    contentPadding = PaddingValues(vertical = 6.dp, horizontal = 12.dp),
                    start = {
                        MyIcon(browser.type.getIcon(), null, Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                    },
                    onClick = {
                        ClipboardUtil.copy(browser.extensionsPage)
                        copiedAddress = browser.extensionsPage
                        Browser.getBrowserByType(browser.type)?.openLink(EMPTY_PAGE)
                    },
                )
            }
        }
        copiedAddress?.let { address ->
            Spacer(Modifier.height(6.dp))
            Text(
                myStringResource(
                    Res.string.browser_extension_guide_address_copied,
                    Res.string.browser_extension_guide_address_copied_createArgs(address = address),
                ),
                fontSize = myTextSizes.sm,
                color = myColors.success,
            )
        }
    }
}

@Composable
private fun FolderPath(path: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SelectionContainer(
            Modifier
                .weight(1f)
                .border(1.dp, myColors.onBackground / 0.1f, myShapes.defaultRounded)
                .background(myColors.surface / 0.5f, myShapes.defaultRounded)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(path, fontSize = myTextSizes.base)
        }
        Spacer(Modifier.width(8.dp))
        ActionButton(myStringResource(Res.string.copy), onClick = { ClipboardUtil.copy(path) })
    }
}

@Composable
private fun Step(
    number: Int,
    description: String,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Row {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(myColors.primary / 0.2f),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", fontSize = myTextSizes.sm, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(top = 2.dp)) {
            Text(description, fontSize = myTextSizes.base)
            if (content != null) {
                Spacer(Modifier.height(8.dp))
                content()
            }
        }
    }
}

private const val EMPTY_PAGE = "about:blank"
