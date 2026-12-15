package com.svdatcore.datload.android.pages.home.sections.cards

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.svdatcore.core.downloader.downloaditem.DownloadJobStatus
import com.svdatcore.core.downloader.monitor.IDownloadItemState
import com.svdatcore.core.downloader.monitor.statusOrFinished
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.ui.myColors

private const val BAR_ANIMATION_MS = 100
private const val SEARCHING_ANIMATION_MS = 1600
private const val SEARCHING_SEGMENT = 0.35f

/** The bar at the bottom of every card. It slides while a running download does not know how far it is. */
@Composable
internal fun CardProgressBar(item: IDownloadItemState, modifier: Modifier = Modifier) {
    val status = item.statusOrFinished()
    val percent = cardPercentOf(item)
    val brush = myColors.cardBarBrush(status)
    when {
        percent != null -> KnownProgressBar(percent / 100f, brush, modifier)
        status is DownloadJobStatus.IsActive -> SearchingProgressBar(brush, modifier)
        else -> KnownProgressBar(0f, brush, modifier)
    }
}

@Composable
private fun KnownProgressBar(progress: Float, brush: Brush, modifier: Modifier) {
    val animated = animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(BAR_ANIMATION_MS, easing = LinearEasing),
        label = "cardProgress",
    )
    Track(modifier.progressSemantics(progress)) {
        drawSegment(brush, start = 0f, end = animated.value)
    }
}

@Composable
private fun SearchingProgressBar(brush: Brush, modifier: Modifier) {
    val position = rememberInfiniteTransition("cardSearching").animateFloat(
        initialValue = -SEARCHING_SEGMENT,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(SEARCHING_ANIMATION_MS, easing = LinearEasing)),
        label = "cardSearchingPosition",
    )
    Track(modifier.progressSemantics()) {
        drawSegment(
            brush = brush,
            start = position.value.coerceAtLeast(0f),
            end = (position.value + SEARCHING_SEGMENT).coerceAtMost(1f),
        )
    }
}

@Composable
private fun Track(modifier: Modifier, drawProgress: DrawScope.() -> Unit) {
    Box(
        modifier
            .height(6.dp)
            .clip(CircleShape)
            .background(myColors.onBackground / 0.15f)
            .drawBehind(drawProgress)
    )
}

private fun DrawScope.drawSegment(brush: Brush, start: Float, end: Float) {
    val left = if (layoutDirection == LayoutDirection.Rtl) 1f - end else start
    drawRoundRect(
        brush = brush,
        topLeft = Offset(left * size.width, 0f),
        size = Size((end - start) * size.width, size.height),
        cornerRadius = CornerRadius(size.height / 2),
    )
}
