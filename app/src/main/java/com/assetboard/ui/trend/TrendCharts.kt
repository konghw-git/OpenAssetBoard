package com.assetboard.ui.trend

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.assetboard.domain.Dates
import com.assetboard.domain.Money
import com.assetboard.domain.NetWorthPoint
import com.assetboard.ui.components.LocalCurrency
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.MASKED
import com.assetboard.ui.components.MorphEasing
import com.assetboard.ui.components.buildMonotoneCubicPath
import com.assetboard.ui.components.fadeInAlpha
import com.assetboard.ui.components.fadeOutAlpha
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Where the plot sits inside the canvas, kept from the last draw so touches map onto it. */
private class PlotX(var left: Float = 0f, var right: Float = 1f)

/**
 * Taps pick the nearest stocktake (tap it again to let go); a horizontal drag scrubs with light
 * haptic ticks across stocktakes. The pick stays after the finger lifts so the numbers can be read.
 */
private fun Modifier.scrub(
    count: Int,
    xOf: (Int) -> Float,
    selected: Int?,
    onSelect: (Int?) -> Unit,
): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentXOf by rememberUpdatedState(xOf)
    this
        .pointerInput(count) {
            detectTapGestures { o ->
                val i = nearest(count, o.x, currentXOf)
                val next = if (i == currentSelected) null else i
                if (next != currentSelected) {
                    currentOnSelect(next)
                    if (next != null) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            }
        }
        .pointerInput(count) {
            detectHorizontalDragGestures { change, _ ->
                val i = nearest(count, change.position.x, currentXOf)
                if (i != currentSelected) {
                    currentOnSelect(i)
                    if (i != null) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            }
        }
}

private fun nearest(count: Int, x: Float, xOf: (Int) -> Float): Int? =
    if (count == 0) null else (0 until count).minBy { abs(xOf(it) - x) }

/** Four round values spanning [lo, hi], so the grid reads 2万 / 4万 rather than 1.87万. */
private fun niceTicks(lo: Long, hi: Long): List<Long> {
    val span = (hi - lo).coerceAtLeast(100L).toDouble()
    val raw = span / 3
    val mag = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * mag }.first { it >= raw }.toLong().coerceAtLeast(1L)
    val first = Math.floorDiv(lo, step) * step
    return (0..4).map { first + it * step }.filter { it <= hi + step / 2 }.take(5)
}

/** An axis figure, or nothing while amounts are hidden. */
private fun axis(v: Long, hide: Boolean): String = if (hide) "" else Money.compact(v)

private fun DrawScope.yGrid(
    ticks: List<Long>,
    py: (Long) -> Float,
    right: Float,
    grid: Color,
    measurer: TextMeasurer,
    style: TextStyle,
    alpha: Float = 1f,
    hide: Boolean = false,
) {
    for (t in ticks) {
        val y = py(t)
        drawLine(grid.copy(alpha = grid.alpha * alpha), Offset(0f, y), Offset(right, y), strokeWidth = 1f)
        val label = measurer.measure(axis(t, hide), style)
        drawText(label, topLeft = Offset(size.width - label.size.width, y - label.size.height / 2f), alpha = alpha)
    }
}

/** Date labels under the plot: the ends always, the middle ones only where they fit. */
private fun DrawScope.xLabels(
    times: List<Long>,
    px: (Long) -> Float,
    bottom: Float,
    left: Float,
    right: Float,
    measurer: TextMeasurer,
    style: TextStyle,
    alpha: Float = 1f,
) {
    if (times.isEmpty()) return
    val lo = times.first()
    val hi = times.last()
    val marks = if (lo == hi) listOf(lo) else (0..3).map { lo + (hi - lo) * it / 3 }
    var lastEnd = Float.NEGATIVE_INFINITY
    marks.forEachIndexed { i, t ->
        val text = measurer.measure(Dates.axis(t), style)
        val x = when (i) {
            0 -> left
            marks.lastIndex -> right - text.size.width
            else -> px(t) - text.size.width / 2f
        }
        val gap = 8.dp.toPx()
        val nextIsLast = i == marks.lastIndex - 1
        val lastStart = right - measurer.measure(Dates.axis(hi), style).size.width
        if (x < lastEnd + gap) return@forEachIndexed
        if (i != marks.lastIndex && nextIsLast && x + text.size.width + gap > lastStart) return@forEachIndexed
        drawText(text, topLeft = Offset(x, bottom + 6.dp.toPx()), alpha = alpha)
        lastEnd = x + text.size.width
    }
}

/**
 * Translucent frosted-glass callout capsule floating above the plot, centered on [x] and clamped
 * cleanly within the canvas bounds, with a directional specular rim and soft lift shadow.
 */
private fun DrawScope.frostedBubble(
    x: Float,
    lines: List<Pair<String, TextStyle>>,
    measurer: TextMeasurer,
    dark: Boolean,
    accent: Color,
) {
    val layouts = lines.map { (t, s) -> measurer.measure(t, s) }
    val padH = 12.dp.toPx()
    val padV = 6.dp.toPx()
    val w = layouts.maxOf { it.size.width } + padH * 2
    val h = layouts.sumOf { it.size.height } + padV * 2
    val left = (x - w / 2).coerceIn(1.dp.toPx(), max(1.dp.toPx(), size.width - w - 1.dp.toPx()))
    val topLeft = Offset(left, 1.dp.toPx())
    val boxSize = Size(w, h)
    val radius = CornerRadius(13.dp.toPx())

    // Subtle soft ambient shadow underneath the glass capsule.
    drawRoundRect(
        color = Color.Black.copy(alpha = if (dark) 0.34f else 0.08f),
        topLeft = Offset(left, 2.5.dp.toPx()),
        size = boxSize,
        cornerRadius = radius,
    )
    // Frosted elevated glass fill.
    val fill = if (dark) Color(0xEE1B2B25) else Color(0xF5FFFFFF)
    drawRoundRect(color = fill, topLeft = topLeft, size = boxSize, cornerRadius = radius)
    // Top subtle tint & specular wash.
    drawRoundRect(
        brush = Brush.verticalGradient(
            listOf(
                accent.copy(alpha = if (dark) 0.16f else 0.09f),
                Color.Transparent,
            ),
            startY = topLeft.y,
            endY = topLeft.y + h * 0.7f,
        ),
        topLeft = topLeft,
        size = boxSize,
        cornerRadius = radius,
    )
    // Directional bevel border.
    val rimTop = if (dark) Color(0x47FFFFFF) else accent.copy(alpha = 0.36f)
    val rimBottom = accent.copy(alpha = if (dark) 0.42f else 0.22f)
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(rimTop, rimBottom),
            start = topLeft,
            end = Offset(topLeft.x + w, topLeft.y + h),
        ),
        topLeft = topLeft,
        size = boxSize,
        cornerRadius = radius,
        style = Stroke(width = 0.85.dp.toPx()),
    )

    var y = topLeft.y + padV
    for (l in layouts) {
        drawText(l, topLeft = Offset(left + (w - l.size.width) / 2, y))
        y += l.size.height
    }
}

/**
 * Net worth over the period: smooth monotone cubic curve, soft gradient area, dashed baseline at
 * the starting value, and a frosted-glass callout capsule with currency symbol on selection.
 */
@Composable
fun NetWorthChart(
    points: List<NetWorthPoint>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hide = LocalHideAmounts.current
    val currency = LocalCurrency.current
    val extra = AppTheme.extra
    val reducedMotion = rememberReducedMotion()
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        color = cs.onSurfaceVariant,
        fontFeatureSettings = "tnum",
    )
    // Drawn in from the left once; a new range then morphs out of the line that was there.
    val reveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) reveal.snapTo(1f)
        else reveal.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
    }
    val last = remember { arrayOfNulls<TrendFrame>(1) }
    val change = remember(points) { Any() }
    val from = remember(change) { if (reducedMotion) null else last[0] }
    val morph = remember(change) { Animatable(if (from == null || reducedMotion) 1f else 0f) }
    LaunchedEffect(morph, reducedMotion) {
        if (reducedMotion) morph.snapTo(1f)
        else morph.animateTo(1f, tween(360, easing = MorphEasing))
    }
    val plot = remember { PlotX() }
    if (points.isEmpty()) return
    val minX = points.first().snapshot.at
    val maxX = points.last().snapshot.at
    fun nx(t: Long) = if (maxX == minX) 0.5f else (t - minX).toFloat() / (maxX - minX)
    fun px(t: Long) = plot.left + (plot.right - plot.left) * nx(t)
    val start = points.first().netWorth
    val line by animateColorAsState(
        if (hide) cs.primary else (extra.signed(points.last().netWorth - start).takeIf { points.size > 1 } ?: cs.primary),
        tween(420),
        label = "line",
    )
    val lo0 = points.minOf { it.netWorth }
    val hi0 = points.maxOf { it.netWorth }
    val pad = max((hi0 - lo0) / 6, max(100L, abs(hi0) / 20))
    val ticks = niceTicks(lo0 - pad, hi0 + pad)
    val lo = min(ticks.first(), lo0)
    val hi = max(ticks.last(), hi0)
    fun ny(v: Long) = if (hide) 0.5f else (v - lo).toFloat() / (hi - lo).coerceAtLeast(1)
    val frame = TrendFrame(
        points.map { nx(it.snapshot.at) to ny(it.netWorth) },
        ticks.map { ny(it) to it },
        points.map { it.snapshot.at },
        ny(start),
    )
    SideEffect { last[0] = frame }

    Canvas(modifier.scrub(points.size, { px(points[it].snapshot.at) }, selected, onSelect)) {
        // Room above the line for the picked stocktake's frosted capsule.
        val top = 46.dp.toPx()
        val bottom = size.height - 24.dp.toPx()
        val t = morph.value
        val old = from?.takeIf { t < 1f && !hide }
        frame.gutter = ticks.maxOf { measurer.measure(axis(it, hide), labelStyle).size.width } + 10.dp.toPx()
        val gutter = if (old != null) old.gutter + (frame.gutter - old.gutter) * t else frame.gutter
        plot.left = 8.dp.toPx()
        plot.right = (size.width - gutter).coerceAtLeast(plot.left + 1f)
        fun sy(n: Float) = bottom - (bottom - top) * n
        fun py(v: Long) = sy(ny(v))
        // Mid-morph a point sits between the old line's height and its own.
        fun my(at: Long, v: Long): Float {
            val n = ny(v)
            val from0 = old?.heightAt(nx(at)) ?: return sy(n)
            return sy(from0 + (n - from0) * t)
        }
        if (old != null) {
            yGrid(old.ticks.map { it.second }, { v -> sy(old.ticks.first { it.second == v }.first) }, plot.right + 4.dp.toPx(), extra.chartGrid, measurer, labelStyle, fadeOutAlpha(t), hide)
            xLabels(old.times, { at -> plot.left + (plot.right - plot.left) * old.nx(at) }, bottom, 0f, plot.right, measurer, labelStyle, fadeOutAlpha(t))
        }
        if (!hide) {
            yGrid(ticks, ::py, plot.right + 4.dp.toPx(), extra.chartGrid, measurer, labelStyle, if (old != null) fadeInAlpha(t) else 1f, hide)
        } else {
            for (f in listOf(0.2f, 0.5f, 0.8f)) {
                val gy = sy(f)
                drawLine(extra.chartGrid, Offset(0f, gy), Offset(plot.right + 4.dp.toPx(), gy), strokeWidth = 1f)
            }
        }
        xLabels(points.map { it.snapshot.at }, ::px, bottom, 0f, plot.right, measurer, labelStyle, if (old != null) fadeInAlpha(t) else 1f)

        // The starting value, for "above the line is a gain".
        if (points.size > 1 && !hide) {
            val y = if (old != null) sy(old.start + (ny(start) - old.start) * t) else py(start)
            drawLine(
                cs.outline.copy(alpha = 0.55f),
                Offset(plot.left, y),
                Offset(plot.right, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())),
            )
        }
        val coords = points.map { p -> Offset(px(p.snapshot.at), my(p.snapshot.at, p.netWorth)) }
        val path = buildMonotoneCubicPath(coords)
        clipRect(right = plot.left + (plot.right - plot.left) * reveal.value + 8.dp.toPx()) {
            if (points.size > 1) {
                val area = Path().apply {
                    addPath(path)
                    lineTo(coords.last().x, bottom)
                    lineTo(coords.first().x, bottom)
                    close()
                }
                drawPath(
                    area,
                    Brush.verticalGradient(
                        listOf(line.copy(alpha = 0.24f), line.copy(alpha = 0.03f), Color.Transparent),
                        startY = top,
                        endY = bottom,
                    ),
                )
                drawPath(path, line, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (points.size <= 40) {
                for (c in coords) {
                    drawCircle(cs.surfaceContainer, 3.5.dp.toPx(), c)
                    drawCircle(line, 3.5.dp.toPx(), c, style = Stroke(1.8.dp.toPx()))
                }
            }
        }

        val pick = selected?.let { points.getOrNull(it) } ?: return@Canvas
        val x = px(pick.snapshot.at)
        val y = my(pick.snapshot.at, pick.netWorth)
        drawLine(
            line.copy(alpha = 0.45f),
            Offset(x, top - 4.dp.toPx()),
            Offset(x, bottom),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
        )
        drawCircle(line.copy(alpha = 0.24f), 10.dp.toPx(), Offset(x, y))
        drawCircle(line, 5.dp.toPx(), Offset(x, y))
        drawCircle(cs.surfaceContainer, 2.2.dp.toPx(), Offset(x, y))
        frostedBubble(
            x = x,
            lines = listOf(
                Dates.date(pick.snapshot.at) to TextStyle(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = cs.onSurfaceVariant,
                    fontFeatureSettings = "tnum",
                ),
                (if (hide) MASKED else currency.symbol + Money.format(pick.netWorth)) to TextStyle(
                    fontSize = 13.sp,
                    color = cs.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
            ),
            measurer = measurer,
            dark = dark,
            accent = line,
        )
    }
}

/**
 * What one draw of [NetWorthChart] showed, on a 0..1 square: the line, the ticks, the dates and
 * the starting value. The next range morphs out of it. [gutter] is filled in by the draw.
 */
private class TrendFrame(
    val shape: List<Pair<Float, Float>>,
    val ticks: List<Pair<Float, Long>>,
    val times: List<Long>,
    val start: Float,
) {
    var gutter = 0f

    fun nx(at: Long): Float = if (times.first() == times.last()) 0.5f else (at - times.first()).toFloat() / (times.last() - times.first())

    /** The line's height at [x] across the plot, straight between its points and flat past its ends. */
    fun heightAt(x: Float): Float {
        if (x <= shape.first().first) return shape.first().second
        if (x >= shape.last().first) return shape.last().second
        val i = shape.indexOfFirst { it.first >= x }
        val (x0, y0) = shape[i - 1]
        val (x1, y1) = shape[i]
        return if (x1 == x0) y1 else y0 + (y1 - y0) * (x - x0) / (x1 - x0)
    }
}

/**
 * Each stocktake as a pair of bars from zero: assets up, debts down, with net worth as the smooth
 * monotone cubic curve between them.
 */
@Composable
fun BalanceBars(
    points: List<NetWorthPoint>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    assetsColor: Color,
    debtsColor: Color,
    netColor: Color,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val hide = LocalHideAmounts.current
    val extra = AppTheme.extra
    val reducedMotion = rememberReducedMotion()
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        color = cs.onSurfaceVariant,
        fontFeatureSettings = "tnum",
    )
    val grow = remember(points.size, points.firstOrNull()?.snapshot?.id) {
        Animatable(if (reducedMotion) 1f else 0f)
    }
    LaunchedEffect(grow, reducedMotion) {
        if (reducedMotion) grow.snapTo(1f)
        else grow.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
    }
    val plot = remember { PlotX() }
    if (points.isEmpty()) return
    val n = points.size
    // Evenly spaced by stocktake, not by date: bars need room, and the order is what matters.
    fun cx(i: Int): Float {
        val slot = (plot.right - plot.left) / n
        return plot.left + slot * (i + 0.5f)
    }
    val top0 = points.maxOf { max(it.assets, it.netWorth) }.coerceAtLeast(1L)
    val bottom0 = points.maxOf { max(it.liabilities, -it.netWorth) }.coerceAtLeast(0L)

    Canvas(modifier.scrub(n, ::cx, selected, onSelect)) {
        val top = 8.dp.toPx()
        val bottom = size.height - 24.dp.toPx()
        val ticks = buildList {
            add(0L)
            add(top0)
            if (bottom0 > 0) add(-bottom0)
        }
        val gutter = ticks.maxOf { measurer.measure(axis(it, hide), labelStyle).size.width } + 10.dp.toPx()
        plot.left = 4.dp.toPx()
        plot.right = (size.width - gutter).coerceAtLeast(plot.left + 1f)
        val total = (top0 + bottom0).toFloat()
        val zero = if (hide) top + (bottom - top) * 0.62f else top + (bottom - top) * (top0 / total)
        fun py(v: Long) = zero - (bottom - top) * (v / total)
        if (hide) {
            for (gy in listOf(top, zero, bottom)) {
                drawLine(
                    if (gy == zero) cs.outline.copy(alpha = 0.65f) else extra.chartGrid,
                    Offset(0f, gy),
                    Offset(plot.right, gy),
                    strokeWidth = if (gy == zero) 1.2f else 1f,
                )
            }
        } else {
            for (t in ticks) {
                val y = py(t)
                drawLine(
                    if (t == 0L) cs.outline.copy(alpha = 0.65f) else extra.chartGrid,
                    Offset(0f, y),
                    Offset(plot.right, y),
                    strokeWidth = if (t == 0L) 1.2f else 1f,
                )
                val label = measurer.measure(axis(t, hide), labelStyle)
                drawText(label, topLeft = Offset(size.width - label.size.width, y - label.size.height / 2f))
            }
        }
        xLabels(
            listOf(0L, (n - 1).toLong()).distinct().map { points[it.toInt()].snapshot.at },
            { t -> cx(points.indexOfFirst { it.snapshot.at == t }) },
            bottom,
            0f,
            plot.right,
            measurer,
            labelStyle,
        )

        val slot = (plot.right - plot.left) / n
        val barW = (slot * 0.56f).coerceIn(2.dp.toPx(), 18.dp.toPx())
        val r = CornerRadius(min(barW / 2, 5.dp.toPx()))
        points.forEachIndexed { i, p ->
            val dim = selected != null && selected != i
            val a = if (dim) 0.35f else 1f
            val x = cx(i) - barW / 2
            val up = if (hide) (zero - top) * 0.50f * grow.value else (zero - py(p.assets)) * grow.value
            val down = if (hide) (bottom - zero) * 0.38f * grow.value else (py(-p.liabilities) - zero) * grow.value
            if (up > 0f) drawRoundRect(assetsColor.copy(alpha = 0.86f * a), Offset(x, zero - up), Size(barW, up), r)
            if (down > 0f) drawRoundRect(debtsColor.copy(alpha = 0.86f * a), Offset(x, zero), Size(barW, down), r)
        }
        // Net worth: smooth monotone cubic curve through the middle of each pair (flat when hidden).
        fun netY(p: NetWorthPoint) =
            if (hide) zero - (zero - top) * 0.25f * grow.value else zero + (py(p.netWorth) - zero) * grow.value
        val netCoords = points.mapIndexed { i, p -> Offset(cx(i), netY(p)) }
        if (n > 1) {
            val path = buildMonotoneCubicPath(netCoords)
            drawPath(path, netColor, style = Stroke(2.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        if (n <= 40 || selected != null) {
            netCoords.forEachIndexed { i, c ->
                if (n > 40 && i != selected) return@forEachIndexed
                if (i == selected) {
                    drawCircle(netColor.copy(alpha = 0.22f), 8.5.dp.toPx(), c)
                }
                drawCircle(cs.surfaceContainer, if (i == selected) 5.dp.toPx() else 3.dp.toPx(), c)
                drawCircle(
                    netColor,
                    if (i == selected) 5.dp.toPx() else 3.dp.toPx(),
                    c,
                    style = Stroke(if (i == selected) 2.5.dp.toPx() else 1.6.dp.toPx()),
                )
            }
        }
    }
}
