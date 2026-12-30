package com.assetboard.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** How long the bar stays after the content stops, before it fades. */
private const val LINGER_MS = 900L
private val BarWidth = 3.dp
private val EdgeInset = 3.dp
private val EndInset = 6.dp
private val MinThumb = 28.dp

/**
 * Where the viewport sits in the content: its top and its length, both as fractions of the
 * whole, plus optional content-padding insets to keep clear of floating top/bottom chrome.
 */
private class Window(
    val start: Float,
    val length: Float,
    val topInsetPx: Float = 0f,
    val bottomInsetPx: Float = 0f,
)

/**
 * [verticalScroll] with the app's scroll bar: a slim thumb on the right edge, showing how far
 * down the page is and how much of it fits, while it moves and for a moment after.
 */
fun Modifier.verticalScrollWithIndicator(state: ScrollState): Modifier =
    scrollIndicator(state) {
        val max = state.maxValue
        if (max <= 0 || max == Int.MAX_VALUE || state.viewportSize <= 0) null
        else {
            val total = (state.viewportSize + max).toFloat()
            Window(state.value / total, state.viewportSize / total)
        }
    }.verticalScroll(state)

/**
 * Scroll bar over a [LazyListState]. Caches every measured item's real pixel height in a map keyed
 * by index and estimates still-unseen items via the median of known heights, eliminating thumb
 * length jumps and backward hops when large hero cards scroll off screen.
 */
fun Modifier.scrollIndicator(state: LazyListState): Modifier = composed {
    val knownSizes = remember(state) { mutableMapOf<Int, Int>() }
    scrollIndicator(state) {
        val info = state.layoutInfo
        val items = info.visibleItemsInfo
        val totalCount = info.totalItemsCount
        val beforePad = info.beforeContentPadding.toFloat().coerceAtLeast(0f)
        val afterPad = info.afterContentPadding.toFloat().coerceAtLeast(0f)
        val containerHeight = info.viewportSize.height.toFloat()
        val innerViewport = if (containerHeight > beforePad + afterPad) {
            containerHeight - beforePad - afterPad
        } else {
            (info.viewportEndOffset - info.viewportStartOffset).toFloat()
        }
        if (items.isEmpty() || totalCount <= 0 || innerViewport <= 0f) {
            null
        } else {
            for (item in items) {
                if (item.size > 0) knownSizes[item.index] = item.size
            }
            if (knownSizes.size > totalCount) {
                knownSizes.keys.removeAll { it >= totalCount }
            }
            val sortedKnown = knownSizes.values.sorted()
            val medianSize = when {
                sortedKnown.isEmpty() -> items.sumOf { it.size }.toFloat() / items.size
                sortedKnown.size % 2 == 1 -> sortedKnown[sortedKnown.size / 2].toFloat()
                else -> (sortedKnown[sortedKnown.size / 2 - 1] + sortedKnown[sortedKnown.size / 2]) * 0.5f
            }
            val spacing = info.mainAxisItemSpacing.toFloat()
            var totalSpan = spacing * (totalCount - 1).coerceAtLeast(0)
            var scrolledBeforeFirst = 0f
            val firstIndex = state.firstVisibleItemIndex.coerceIn(0, totalCount - 1)
            for (idx in 0 until totalCount) {
                val h = knownSizes[idx]?.toFloat() ?: medianSize
                totalSpan += h
                if (idx < firstIndex) scrolledBeforeFirst += h + spacing
            }
            if (totalSpan <= innerViewport + 1f || (!state.canScrollForward && !state.canScrollBackward)) {
                null
            } else {
                val lengthFraction = (innerViewport / totalSpan).coerceIn(0.03f, 0.96f)
                val maxScroll = (totalSpan - innerViewport).coerceAtLeast(1f)
                val progress = when {
                    !state.canScrollBackward -> 0f
                    !state.canScrollForward -> 1f
                    else -> ((scrolledBeforeFirst + state.firstVisibleItemScrollOffset) / maxScroll).coerceIn(0f, 1f)
                }
                Window(
                    start = progress * (1f - lengthFraction),
                    length = lengthFraction,
                    topInsetPx = beforePad,
                    bottomInsetPx = afterPad,
                )
            }
        }
    }
}

private fun Modifier.scrollIndicator(state: ScrollableState, window: () -> Window?): Modifier = composed {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val color = if (dark) Color.White.copy(alpha = 0.40f) else cs.onSurface.copy(alpha = 0.38f)
    val moving = state.isScrollInProgress
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(moving) {
        if (moving) shown = true
        else {
            delay(LINGER_MS)
            shown = false
        }
    }
    val alpha by animateFloatAsState(
        if (shown) 1f else 0f,
        if (reducedMotion) snap() else tween(if (shown) 120 else 420),
        label = "scrollbar",
    )
    drawWithContent {
        drawContent()
        if (alpha > 0f) window()?.let { drawBar(it, color.copy(alpha = color.alpha * alpha)) }
    }
}

private fun ContentDrawScope.drawBar(w: Window, color: Color) {
    val baseInset = EndInset.toPx()
    val minThumbPx = MinThumb.toPx()
    val paddedTop = baseInset + w.topInsetPx
    val paddedBottom = baseInset + w.bottomInsetPx
    val usePadded = size.height - paddedTop - paddedBottom >= minThumbPx * 1.4f
    val topBound = if (usePadded) paddedTop else baseInset
    val bottomBound = if (usePadded) paddedBottom else baseInset
    val track = size.height - topBound - bottomBound
    if (track <= 0f) return
    val length = (track * w.length).coerceIn(minThumbPx.coerceAtMost(track), track)
    val fraction = (w.start / (1f - w.length).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
    val top = topBound + (track - length) * fraction
    val width = BarWidth.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(size.width - EdgeInset.toPx() - width, top),
        size = Size(width, length),
        cornerRadius = CornerRadius(width / 2),
    )
}
