package com.svdatcore.datload.desktop.pages.addDownload

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.v2.WindowBoundsProvider
import androidx.compose.ui.window.v2.WindowPositionProvider
import androidx.compose.ui.window.v2.WindowSizeProvider
import androidx.compose.ui.window.v2.rememberWindowState
import com.svdatcore.datload.desktop.DesktopAddDownloadDialogManager
import com.svdatcore.datload.desktop.pages.addDownload.multiple.DesktopAddMultiDownloadComponent
import com.svdatcore.datload.desktop.pages.addDownload.multiple.AddMultiItemPage
import com.svdatcore.datload.desktop.pages.addDownload.single.AddDownloadPage
import com.svdatcore.datload.shared.pages.adddownload.single.BaseAddSingleDownloadComponent
import com.svdatcore.datload.desktop.window.custom.CustomWindow
import com.svdatcore.datload.desktop.window.custom.WindowIcon
import com.svdatcore.datload.desktop.window.custom.rememberWindowController
import com.svdatcore.datload.desktop.youtube.tools.ToolboxState
import com.svdatcore.datload.desktop.youtube.ui.YouTubeNewDownloadInputs
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.pages.adddownload.AddDownloadComponent
import com.svdatcore.datload.shared.pages.zippreview.ZipPreviewRequest
import com.svdatcore.datload.shared.torrent.ui.TORRENT_FILES_HEIGHT
import com.svdatcore.datload.shared.torrent.ui.TorrentFileSelection
import com.svdatcore.datload.shared.torrent.ui.TorrentNewDownloadInputs
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.theme.LocalUiScale
import com.svdatcore.core.util.compose.resources.myStringResource
import com.svdatcore.core.util.desktop.PlatformAppActivator
import com.svdatcore.core.util.desktop.screen.applyUiScale

@Composable
fun ShowAddDownloadDialogs(
    component: DesktopAddDownloadDialogManager,
    onRequestZipPreview: (ZipPreviewRequest) -> Unit,
) {
    val openedAddDownloadDialogs = component.openedAddDownloadDialogs.collectAsState().value
    for (addDownloadComponent in openedAddDownloadDialogs) {
        key(addDownloadComponent.id) {
            AddDownloadWindow(
                addDownloadComponent = addDownloadComponent,
                onRequestClose = {
                    component.closeAddDownloadDialog(addDownloadComponent.id)
                },
                onRequestZipPreview = onRequestZipPreview,
            )
        }
    }
}

@Composable
private fun AddDownloadWindow(
    addDownloadComponent: AddDownloadComponent,
    onRequestClose: () -> Unit,
    onRequestZipPreview: (ZipPreviewRequest) -> Unit,
) {
    val shouldShowWindow by addDownloadComponent.shouldShowWindow.collectAsState()
    if (!shouldShowWindow) return
    val uiScale = LocalUiScale.current
    when (addDownloadComponent) {
        is BaseAddSingleDownloadComponent -> {
            val h = addDownloadComponent.windowHeight().applyUiScale(uiScale)
            val w = 500.applyUiScale(uiScale)
            val size = remember {
                DpSize(
                    height = h.dp,
                    width = w.dp,
                )
            }

            val state = rememberWindowState(
                initialBoundsProvider = WindowBoundsProvider(
                    sizeProvider = WindowSizeProvider.Fixed(
                        size = size
                    ),
                    positionProvider = WindowPositionProvider.AlignedToScreenAvailableBounds(Alignment.Center)
                )
            )
            CustomWindow(
                state = state,
                onCloseRequest = onRequestClose,
                alwaysOnTop = true,
                minSize = DpSize(w.dp, h.dp),
                windowController = rememberWindowController(
                    title = myStringResource(Res.string.add_download),
                ),
            ) {
                LaunchedEffect(Unit) {
                    PlatformAppActivator.active()
                }
//                    BringToFront()
                WindowIcon(MyIcons.appIcon)
                AddDownloadPage(addDownloadComponent, onRequestZipPreview)
            }
        }

        is DesktopAddMultiDownloadComponent -> {
            val h = 450
            val w = 800
            val state = rememberWindowState(
                initialBoundsProvider = WindowBoundsProvider(
                    sizeProvider = WindowSizeProvider.Fixed(
                        height = h.dp,
                        width = w.dp,
                    ),
                    positionProvider = WindowPositionProvider.AlignedToScreenAvailableBounds(Alignment.Center)
                )
            )
            CustomWindow(
                state = state,
                onCloseRequest = onRequestClose,
                alwaysOnTop = true,
                minSize = DpSize(w.dp, h.dp),
                windowController = rememberWindowController(
                    title = myStringResource(Res.string.add_download),
                ),
            ) {
                LaunchedEffect(Unit) {
                    PlatformAppActivator.active()
                }
//                    BringToFront()
                WindowIcon(MyIcons.appIcon)
                AddMultiItemPage(addDownloadComponent)
            }
        }
    }
}

/**
 * The window grows when its minimum height does, for example when the installation panel of YouTube appears.
 */
@Composable
private fun BaseAddSingleDownloadComponent.windowHeight(): Int {
    return SINGLE_WINDOW_HEIGHT + when (val inputs = downloadInputsComponent) {
        is YouTubeNewDownloadInputs -> youTubeHeight(inputs)
        is TorrentNewDownloadInputs -> torrentFilesHeight(inputs.files)
        else -> 0
    }
}

@Composable
private fun youTubeHeight(inputs: YouTubeNewDownloadInputs): Int {
    val components by inputs.components.state.collectAsState()
    val panelHeight = when (components) {
        is ToolboxState.Missing, is ToolboxState.Installing -> YOUTUBE_PANEL_HEIGHT
        is ToolboxState.Ready, ToolboxState.Unknown -> 0
    }
    return YOUTUBE_FORMAT_HEIGHT + panelHeight
}

@Composable
internal fun torrentFilesHeight(selection: TorrentFileSelection): Int {
    val files by selection.files.collectAsState()
    return if (files.isEmpty()) 0 else TORRENT_FILES_HEIGHT.value.toInt() + TORRENT_FILES_MARGIN
}

private const val SINGLE_WINDOW_HEIGHT = 265
private const val TORRENT_FILES_MARGIN = 8
private const val YOUTUBE_FORMAT_HEIGHT = 44
private const val YOUTUBE_PANEL_HEIGHT = 80

//it seems not affect at all
//@Composable
//private fun WindowScope.BringToFront() {
//    LaunchedEffect(Unit) {
//        window.toFront()
//        window.requestFocus()
//    }
//}
