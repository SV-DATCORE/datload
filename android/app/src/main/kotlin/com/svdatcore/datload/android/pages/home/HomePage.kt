package com.svdatcore.datload.android.pages.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.svdatcore.datload.android.pages.enterurl.EnterNewURLPage
import com.svdatcore.datload.android.pages.home.sections.DownloadQRDialog
import com.svdatcore.datload.android.pages.home.sections.sort.RenderSortMenu
import com.svdatcore.datload.android.pages.qrcode.rememberQrCodeScannerLauncher
import com.svdatcore.datload.android.ui.menu.RenderMenuInSinglePage
import com.svdatcore.datload.android.util.AndroidIntentUtils
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.pages.home.BaseHomeComponent
import com.svdatcore.datload.shared.pages.home.CategoryDeletePromptState
import com.svdatcore.datload.shared.pages.home.ConfirmPromptState
import com.svdatcore.datload.shared.pages.home.DeletePromptState
import com.svdatcore.datload.shared.ui.widget.rememberMyComponentCustomRectPositionProvider
import com.svdatcore.datload.shared.util.OnFullyDismissed
import com.svdatcore.datload.shared.util.ResponsiveDialog
import com.svdatcore.datload.shared.util.mvi.HandleEffects
import com.svdatcore.datload.shared.util.rememberChild
import com.svdatcore.datload.shared.util.rememberResponsiveDialogState
import com.svdatcore.core.util.compose.asStringSource
import kotlinx.coroutines.launch


@Composable
fun HomePage(component: HomeComponent) {
    var showDeletePromptState by remember {
        mutableStateOf(null as DeletePromptState?)
    }
    var showDeleteCategoryPromptState by remember {
        mutableStateOf(null as CategoryDeletePromptState?)
    }
    var showConfirmPrompt by remember {
        mutableStateOf(null as ConfirmPromptState?)
    }
    val gridState = rememberLazyGridState()
    val downloadList by component.sortedDownloadList.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val qrCodeScannerLaunch = rememberQrCodeScannerLauncher {
        component.onQRCodeScanned(it)
    }
    HandleEffects(component) { effect ->
        when (effect) {
            is BaseHomeComponent.Effects.Common -> {
                when (effect) {
                    is BaseHomeComponent.Effects.Common.DeleteItems -> {
                        if (effect.list.isNotEmpty()) {
                            showDeletePromptState = DeletePromptState(
                                downloadList = effect.list,
                                finishedCount = effect.finishedCount,
                                unfinishedCount = effect.unfinishedCount,
                            )
                        }
                    }

                    is BaseHomeComponent.Effects.Common.DeleteCategory -> {
                        showDeleteCategoryPromptState = CategoryDeletePromptState(effect.category)
                    }

                    is BaseHomeComponent.Effects.Common.AutoCategorize -> {
                        showConfirmPrompt = ConfirmPromptState(
                            title = Res.string.confirm_auto_categorize_downloads_title.asStringSource(),
                            description = Res.string.confirm_auto_categorize_downloads_description.asStringSource(),
                            onConfirm = component::onConfirmAutoCategorize
                        )
                    }

                    is BaseHomeComponent.Effects.Common.ResetCategoriesToDefault -> {
                        showConfirmPrompt = ConfirmPromptState(
                            title = Res.string.confirm_reset_to_default_categories_title.asStringSource(),
                            description = Res.string.confirm_reset_to_default_categories_description.asStringSource(),
                            onConfirm = component::onConfirmResetCategories
                        )
                    }

                    is BaseHomeComponent.Effects.Common.ScrollToDownloadItem -> {
                        val id = effect.downloadId
                        val positionOrNull = downloadList
                            .indexOfFirst { it.id == id }
                            .takeIf { it != -1 }

                        positionOrNull?.let { index ->
                            if (effect.skipIfVisible) {
                                val isVisible = gridState.layoutInfo.visibleItemsInfo.any {
                                    it.index == index
                                }
                                if (isVisible) {
                                    return@let
                                }
                            }
                            coroutineScope.launch {
                                gridState.scrollToItem(index)
                            }
                        }
                    }
                }
            }

            is HomeComponent.Effects -> {
                when (effect) {
                    is HomeComponent.Effects.ShareFiles -> {
                        AndroidIntentUtils.shareFiles(context, effect.files)
                    }
                    is HomeComponent.Effects.ScanQRCode -> {
                        qrCodeScannerLaunch()
                    }
                }
            }
            else -> {}
        }
    }
    HomeContent(component, gridState)

    val enterNewURLComponent = component.enterNewLinkSlot.rememberChild()
    val state = rememberResponsiveDialogState(false)
    LaunchedEffect(enterNewURLComponent) {
        if (enterNewURLComponent == null) {
            state.hide()
        } else {
            state.show()
        }
    }
    state.OnFullyDismissed {
        component.closeEnterNewURLWindow()
    }
    val onDismissEnterNewURLComponent = {
        state.hide()
    }
    ResponsiveDialog(
        state = state,
        onDismiss = onDismissEnterNewURLComponent
    ) {
        enterNewURLComponent?.let {
            EnterNewURLPage(it, onDismissEnterNewURLComponent)
        }
    }
    RenderPrompts(
        component = component,
        showDeletePromptState = showDeletePromptState,
        showDeleteCategoryPrompt = showDeleteCategoryPromptState,
        showConfirmPrompt = showConfirmPrompt,
        closeConfirmPrompt = {
            showConfirmPrompt = null
        },
        closeDeleteCategoryPrompt = {
            showDeleteCategoryPromptState = null
        },
        closeDeletePrompt = {
            showDeletePromptState = null
        },
    )

    val showQRCode by component.copyQRCodeScreen.collectAsState()
    showQRCode?.let {
        DownloadQRDialog(
            data = it,
            onClose = component::closeQRCodeScreen
        )
    }
}

@Composable
fun Footer(
    modifier: Modifier,
    component: HomeComponent,
) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val selectionList by component.selectionList.collectAsState()
        AnimatedContent(
            selectionList.isNotEmpty(),
            transitionSpec = {
                val enter = slideInVertically(tween()) { it } + fadeIn(tween())
                val exit = slideOutVertically(tween()) { it } + fadeOut(tween())
                enter togetherWith exit
            },
            modifier = Modifier
        ) { hasSelection ->
            val commonModifier = Modifier
                .navigationBarsPadding()
                .padding(bottom = 8.dp)
            if (hasSelection) {
                RenderDownloadOptions(
                    modifier = commonModifier,
                    component = component,
                )
            } else {
                BottomNavigation(
                    commonModifier,
                    component,
                )
            }
        }
    }
}

@Composable
fun RenderAboveBottonNavigation(component: HomeComponent, modifier: Modifier) {
    val enter = fadeIn() + expandIn { IntSize(it.width, 0) }
    val exit = fadeOut() + shrinkOut { IntSize(it.width, 0) }
    RenderSortMenu(component, modifier, enter, exit)
    RenderStatusFilterMenu(component, modifier, enter, exit)
}

@Composable
private fun RenderDownloadOptions(
    modifier: Modifier,
    component: HomeComponent,
) {
    val selection by component.selectionList.collectAsState()
    val downloadList by component.sortedDownloadList.collectAsState()
    val filterMode by component.filterMode
    val selectedQueue = (filterMode as? HomeComponent.FilterMode.Queue)?.queue
    SelectionMenuBox(
        modifier = modifier,
        options = component.downloadActions.androidMenu,
        onRequestClose = component::clearSelection,
        renderSubMenu = { optionMenuProps, onRequestClose ->
            val state = rememberResponsiveDialogState(false)
            val onDismiss = {
                state.hide()
            }
            LaunchedEffect(optionMenuProps) {
                if (optionMenuProps == null) {
                    state.hide()
                } else {
                    state.show()
                }
            }
            state.OnFullyDismissed {
                onRequestClose()
            }
            optionMenuProps?.let {
                Popup(
                    popupPositionProvider = rememberMyComponentCustomRectPositionProvider(
                        providedAnchorBounds = it.layoutCoordinates.boundsInWindow().roundToIntRect(),
                        anchor = Alignment.TopEnd,
                        alignment = Alignment.TopStart,
                        offset = DpOffset(0.dp, (-4).dp)
                    ),
                    properties = PopupProperties(
                        focusable = true,
                        dismissOnClickOutside = true,
                    ),
                    onDismissRequest = onDismiss,
                ) {
                    RenderMenuInSinglePage(
                        optionMenuProps.subMenu,
                        onDismiss,
                        Modifier.width(IntrinsicSize.Max)
                    )
                }
            }
        },
        onRequestSelectAll = component::selectAll,
        onRequestSelectInside = component::onRequestSelectInside,
        onRequestInvertSelection = component::onRequestInvertSelection,
        selectionCount = selection.size,
        total = downloadList.size,
        queueItemsMenu = selectedQueue?.let {
            QueueSelectedItemsMenuProps(
                queueName = it.name,
                onRequestQueueItemsUp = component::reorderQueueItemsUp,
                onRequestQueueItemsDown = component::reorderQueueItemsDown,
                onRequestRemoveItemsFromQueue = component::removeQueueItems,
            )
        }
    )
}
