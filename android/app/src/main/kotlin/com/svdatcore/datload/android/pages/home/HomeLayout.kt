package com.svdatcore.datload.android.pages.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.svdatcore.core.util.compose.modifiers.silentClickable
import com.svdatcore.datload.android.pages.home.sections.rail.homeRailWidth
import com.svdatcore.datload.android.ui.page.FooterFade
import com.svdatcore.datload.android.ui.page.rememberHeaderAlpha
import com.svdatcore.datload.shared.util.ui.myColors

/** From this width on, the bottom bar sits beside the rail instead of taking room from its height. */
private val wideWindowMinWidth = 600.dp
private val contentMargin = 12.dp
private val popupMargin = 16.dp
private const val MAX_HEADER_ALPHA = 0.9f

/** The parts of the home screen. The paddings keep their content clear of the system bars and of the other parts. */
internal class HomeSlots(
    val rail: @Composable (contentPadding: PaddingValues) -> Unit,
    val linkBar: @Composable () -> Unit,
    val downloads: @Composable (contentPadding: PaddingValues) -> Unit,
    val bottomBar: @Composable () -> Unit,
    /** The menus opened from the bottom bar, which show above it. */
    val menus: @Composable (Modifier) -> Unit,
)

/**
 * Places the rail on the side, the link bar on top of the downloads and the bottom bar over them.
 * On a narrow window the bottom bar takes the whole width and the rail stops above it.
 */
@Composable
internal fun HomeLayout(
    slots: HomeSlots,
    gridState: LazyGridState,
    isDimmed: Boolean,
    onDimClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val horizontalInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
    val sideInsets = horizontalInsets.asPaddingValues()
    val startInset = sideInsets.calculateStartPadding(direction)
    val endInset = sideInsets.calculateEndPadding(direction)
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    val bottomBarHeight = with(density) { bottomBarHeightPx.toDp() }

    BoxWithConstraints(modifier.fillMaxSize().background(myColors.background)) {
        val isWide = maxWidth >= wideWindowMinWidth
        val bottomBarStart = if (isWide) homeRailWidth else 0.dp
        Row(Modifier.fillMaxSize()) {
            slots.rail(
                PaddingValues(
                    start = startInset,
                    top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                    bottom = if (isWide) {
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    } else {
                        bottomBarHeight
                    },
                )
            )
            DownloadsArea(slots, gridState, endInset, bottomBarHeight, Modifier.weight(1f))
        }
        DimmedOverlay(isDimmed, onDimClick)
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .onSizeChanged { bottomBarHeightPx = it.height }
                .padding(start = bottomBarStart)
                .windowInsetsPadding(horizontalInsets)
        ) {
            slots.bottomBar()
        }
        slots.menus(
            Modifier
                .align(Alignment.BottomCenter)
                .statusBarsPadding()
                .padding(
                    start = startInset + bottomBarStart + popupMargin,
                    end = endInset + popupMargin,
                    bottom = bottomBarHeight,
                )
        )
    }
}

@Composable
private fun DownloadsArea(
    slots: HomeSlots,
    gridState: LazyGridState,
    endInset: Dp,
    bottomBarHeight: Dp,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerAlpha = rememberHeaderAlpha(gridState, headerHeightPx.toFloat())
    val headerColor = myColors.background
    Box(modifier.fillMaxHeight()) {
        slots.downloads(
            PaddingValues(
                start = contentMargin,
                top = with(density) { headerHeightPx.toDp() },
                end = contentMargin + endInset,
                bottom = bottomBarHeight,
            )
        )
        FooterFade(bottomBarHeight)
        Box(
            Modifier
                .fillMaxWidth()
                .onSizeChanged { headerHeightPx = it.height }
                .drawBehind { drawRect(headerColor, alpha = headerAlpha.value * MAX_HEADER_ALPHA) }
                .statusBarsPadding()
                .padding(start = contentMargin, top = contentMargin, end = contentMargin + endInset, bottom = 10.dp)
        ) {
            slots.linkBar()
        }
    }
}

@Composable
private fun DimmedOverlay(isVisible: Boolean, onClick: () -> Unit) {
    AnimatedVisibility(isVisible, enter = fadeIn(), exit = fadeOut()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .silentClickable(onClick = onClick)
        )
    }
}
