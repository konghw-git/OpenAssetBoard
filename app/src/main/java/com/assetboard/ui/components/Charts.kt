package com.assetboard.ui.components

import com.assetboard.domain.AppClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.assetboard.domain.Dates
import com.assetboard.domain.Money
import com.assetboard.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

data class ChartPoint(val x: Long, val y: Long)

data class ChartSeries(
    val points: List<ChartPoint>,
    val color: Color,
    val fill: Boolean = false,
    val dashed: Boolean = false,
)

/**
 * Fritsch-Carlson monotone cubic Hermite spline through ordered [points]: smooth C1 curve that
 * never overshoots above local maxima or dips below local minima.
 */
internal fun buildMonotoneCubicPath(points: List<Offset>): Path {
    val path = Path()
    val n = points.size
    if (n == 0) return path
    path.moveTo(points[0].x, points[0].y)
    if (n == 1) return path
    if (n == 2) {
        path.lineTo(points[1].x, points[1].y)
        return path
    }

    val delta = FloatArray(n - 1)
    for (k in 0 until n - 1) {
        val dx = points[k + 1].x - points[k].x
        delta[k] = if (dx <= 0.5f) 0f else (points[k + 1].y - points[k].y) / dx
    }

    val m = FloatArray(n)
    m[0] = delta[0]
    m[n - 1] = delta[n - 2]
    for (k in 1 until n - 1) {
        val d0 = delta[k - 1]
        val d1 = delta[k]
        m[k] = if (d0 * d1 <= 0f) 0f else (d0 + d1) * 0.5f
    }

    for (k in 0 until n - 1) {
        val dk = delta[k]
        if (dk == 0f) {
            m[k] = 0f
            m[k + 1] = 0f
        } else {
            val alpha = m[k] / dk
            val beta = m[k + 1] / dk
            val sq = alpha * alpha + beta * beta
            if (sq > 9f) {
                val tau = 3f / sqrt(sq)
                m[k] = tau * alpha * dk
                m[k + 1] = tau * beta * dk
            }
        }
    }

    for (k in 0 until n - 1) {
        val p0 = points[k]
        val p1 = points[k + 1]
        val dx = p1.x - p0.x
        if (dx <= 0.5f) {
            path.lineTo(p1.x, p1.y)
        } else {
            val step = dx / 3f
            path.cubicTo(
                p0.x + step,
                p0.y + m[k] * step,
                p1.x - step,
                p1.y - m[k + 1] * step,
                p1.x,
                p1.y,
            )
        }
    }
    return path
}

/**
 * Line chart for money or metrics over time. The first series drives selection: tap a point to pin
 * its reading (tap the pinned point or gutter to release), or drag horizontally to scrub with
 * subtle haptic ticks.
 *
 * [target] (a dashed level line with its label) and [band] (a tinted range) are background:
 * they never widen the y range, never take part in the selection, and are clipped to what the
 * data shows, so a far-away target cannot flatten the line into the axis.
 */
@Composable
fun LineChart(
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
    formatY: (Long) -> String = Money::compact,
    formatX: (Long) -> String = Dates::axis,
    onSelect: (Int?) -> Unit = {},
    target: Long? = null,
    targetLabel: String? = null,
    band: LongRange? = null,
    maskWhenHidden: Boolean = true,
) {
    val hidden = LocalHideAmounts.current && maskWhenHidden
    val reducedMotion = rememberReducedMotion()
    val measurer = rememberTextMeasurer()
    val haptic = LocalHapticFeedback.current
    val grid = AppTheme.extra.chartGrid
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val guideColor = MaterialTheme.colorScheme.outline
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val targetColor = MaterialTheme.colorScheme.tertiary
    val bandColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
    val labelStyle = remember(labelColor) {
        TextStyle(
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = labelColor,
            fontFeatureSettings = "tnum",
        )
    }
    var selected by remember(series) { mutableStateOf<Int?>(null) }
    val latestOnSelect by rememberUpdatedState(onSelect)
    LaunchedEffect(hidden) {
        if (hidden && selected != null) {
            selected = null
            latestOnSelect(null)
        }
    }
    val reveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) reveal.snapTo(1f)
        else if (reveal.value < 1f) reveal.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
    }
    // The frame last drawn; a change of data morphs from it.
    val last = remember { arrayOfNulls<ChartFrame>(1) }
    val change = remember(series, band, target, targetLabel) { Any() }
    val from = remember(change) { if (reducedMotion) null else last[0] }
    val morph = remember(change) { Animatable(if (from == null || reducedMotion) 1f else 0f) }
    LaunchedEffect(morph, reducedMotion) {
        if (reducedMotion) morph.snapTo(1f)
        else if (morph.value < 1f) morph.animateTo(1f, tween(360, easing = MorphEasing))
    }

    // Plot bounds from the last draw, so touch x maps onto the same axis the lines use.
    val plotBounds = remember { floatArrayOf(0f, 1f) }
    val primary = series.firstOrNull()?.points.orEmpty()
    val allPoints = series.flatMap { it.points }
    if (allPoints.isEmpty()) {
        Box(modifier.semantics { contentDescription = "折线图，还没有数据" }, contentAlignment = Alignment.Center) {
            Text("还没有数据", style = MaterialTheme.typography.bodyMedium, color = labelColor)
        }
        return
    }
    if (hidden) {
        Box(modifier.semantics { contentDescription = "折线图，金额已隐藏" }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val top = 8.dp.toPx()
                val bottom = size.height - 20.dp.toPx()
                for (i in 0..3) {
                    val y = bottom - (bottom - top) * (i / 3f)
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                }
            }
            Text("金额已隐藏", style = MaterialTheme.typography.bodyMedium, color = labelColor)
        }
        return
    }
    val minX = allPoints.minOf { it.x }
    val maxX = allPoints.maxOf { it.x }
    var minY = allPoints.minOf { it.y }
    var maxY = allPoints.maxOf { it.y }
    if (minY == maxY) {
        val pad = max(100L, abs(minY) / 10)
        minY -= pad
        maxY += pad
    } else {
        val pad = (maxY - minY) / 8
        minY -= pad
        maxY += pad
    }
    fun nx(x: Long): Float = if (maxX == minX) 0.5f else (x - minX).toFloat() / (maxX - minX).toFloat()
    fun ny(y: Long): Float = (y - minY).toFloat() / (maxY - minY).toFloat()
    val frame = remember(series, band, target, targetLabel, formatY, formatX, measurer, labelStyle, targetColor) {
        val yTexts = (0..3).map { i -> formatY(minY + (maxY - minY) * i / 3) }
        val xTexts = listOfNotNull(formatX(minX), formatX(maxX).takeIf { maxX != minX })
        ChartFrame(
            shape = primary.map { nx(it.x) to ny(it.y) },
            yTexts = yTexts,
            xTexts = xTexts,
            yLayouts = yTexts.map { measurer.measure(it, labelStyle) },
            xLayouts = xTexts.map { measurer.measure(it, labelStyle) },
            targetLayout = targetLabel?.let { measurer.measure(it, labelStyle.copy(color = targetColor)) },
            band = band?.let { ny(it.first).coerceIn(0f, 1f) to ny(it.last).coerceIn(0f, 1f) }?.takeIf { it.second > it.first },
            target = target?.takeIf { it in minY..maxY }?.let(::ny),
            targetLabel = targetLabel,
        )
    }
    SideEffect { last[0] = frame }

    val chartDescription = remember(primary, frame, formatY) {
        buildString {
            append("趋势折线图，共 ${primary.size} 个数据点")
            if (frame.xTexts.isNotEmpty()) append("，范围 ").append(frame.xTexts.joinToString(" 至 "))
            primary.lastOrNull()?.let { append("，最新 ").append(formatY(it.y)) }
        }
    }

    fun updateSelection(next: Int?, tick: Boolean = true) {
        if (next != selected) {
            selected = next
            latestOnSelect(next)
            if (tick && next != null) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    Canvas(
        modifier
            .semantics { contentDescription = chartDescription }
            .pointerInput(series) {
                detectTapGestures { offset ->
                    if (selected != null && offset.x > plotBounds[1] + 12.dp.toPx()) {
                        updateSelection(null, tick = false)
                        return@detectTapGestures
                    }
                    val hit = nearestIndex(primary, offset.x, plotBounds, minX, maxX)
                    if (hit != null && hit == selected) {
                        updateSelection(null, tick = false)
                    } else {
                        updateSelection(hit, tick = true)
                    }
                }
            }
            .pointerInput(series) {
                detectHorizontalDragGestures { change, _ ->
                    val hit = nearestIndex(primary, change.position.x, plotBounds, minX, maxX)
                    updateSelection(hit, tick = true)
                }
            },
    ) {
        val t = morph.value
        val old = from?.takeIf { t < 1f }
        val top = 8.dp.toPx()
        val bottom = size.height - 22.dp.toPx()
        frame.gutter = frame.maxYWidth + 8.dp.toPx()
        val gutter = if (old != null) old.gutter + (frame.gutter - old.gutter) * t else frame.gutter
        val inset = 6.dp.toPx()
        val left = inset
        val right = (size.width - gutter).coerceAtLeast(left + 1f)
        plotBounds[0] = left
        plotBounds[1] = right
        fun sx(n: Float): Float = left + (right - left) * n
        fun sy(n: Float): Float = bottom - (bottom - top) * n
        fun px(x: Long): Float = sx(nx(x))
        // Mid-morph a point sits between the old line's height and its own.
        fun py(x: Long, y: Long): Float {
            val n = ny(y)
            val start = old?.heightAt(nx(x)) ?: return sy(n)
            return sy(start + (n - start) * t)
        }

        // Grid at fixed quarters, so only the labels change; old and new labels cross-fade.
        for (i in 0..3) {
            val y = sy(i / 3f)
            drawLine(grid, Offset(0f, y), Offset(right + inset, y), strokeWidth = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            if (old != null) {
                val o = old.yLayouts[i]
                drawText(o, topLeft = Offset(size.width - o.size.width, y - o.size.height / 2f), alpha = fadeOutAlpha(t))
            }
            val l = frame.yLayouts[i]
            drawText(l, topLeft = Offset(size.width - l.size.width, y - l.size.height / 2f), alpha = if (old != null) fadeInAlpha(t) else 1f)
        }
        fun xLabels(layouts: List<TextLayoutResult>, alpha: Float) {
            layouts.getOrNull(0)?.let { drawText(it, topLeft = Offset(0f, bottom + 4.dp.toPx()), alpha = alpha) }
            layouts.getOrNull(1)?.let { l ->
                drawText(l, topLeft = Offset((right - l.size.width).coerceAtLeast(0f), bottom + 4.dp.toPx()), alpha = alpha)
            }
        }
        if (old != null && old.xTexts != frame.xTexts) {
            xLabels(old.xLayouts, fadeOutAlpha(t))
            xLabels(frame.xLayouts, fadeInAlpha(t))
        } else {
            xLabels(frame.xLayouts, 1f)
        }

        // Background: the band and the target, only where they fall inside the plotted range.
        fun background(f: ChartFrame, alpha: Float) {
            f.band?.let { (lo, hi) ->
                drawRect(bandColor.copy(alpha = bandColor.alpha * alpha), topLeft = Offset(left - inset, sy(hi)), size = Size(right - left + inset * 2, sy(lo) - sy(hi)))
            }
            f.target?.let { n ->
                val y = sy(n)
                drawLine(
                    targetColor.copy(alpha = alpha),
                    Offset(left - inset, y),
                    Offset(right + inset, y),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
                f.targetLayout?.let { layout ->
                    val above = y - layout.size.height - 2.dp.toPx()
                    drawText(layout, topLeft = Offset((right - layout.size.width - 2.dp.toPx()).coerceAtLeast(0f), if (above >= top) above else y + 2.dp.toPx()), alpha = alpha)
                }
            }
        }
        if (old != null) background(old, 1f - t)
        background(frame, if (old != null) t else 1f)

        clipRect(right = left + (right - left) * reveal.value + inset) {
            for (s in series.asReversed()) {
                val pts = s.points
                if (pts.isEmpty()) continue
                if (pts.size == 1) {
                    drawCircle(s.color, 4.dp.toPx(), Offset(px(pts[0].x), py(pts[0].x, pts[0].y)))
                    continue
                }
                val coords = pts.map { p -> Offset(px(p.x), py(p.x, p.y)) }
                val path = buildMonotoneCubicPath(coords)
                if (s.fill) {
                    val area = Path().apply {
                        addPath(path)
                        lineTo(coords.last().x, bottom)
                        lineTo(coords.first().x, bottom)
                        close()
                    }
                    drawPath(
                        area,
                        Brush.verticalGradient(
                            listOf(s.color.copy(alpha = 0.24f), s.color.copy(alpha = 0f)),
                            startY = top,
                            endY = bottom,
                        ),
                    )
                }
                drawPath(
                    path,
                    s.color,
                    style = Stroke(
                        width = 2.25.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null,
                    ),
                )
                if (pts.size <= 24 && !s.dashed) {
                    for (c in coords) {
                        drawCircle(surface, 3.dp.toPx(), c)
                        drawCircle(s.color, 3.dp.toPx(), c, style = Stroke(1.6.dp.toPx()))
                    }
                }
            }
        }

        selected?.let { idx ->
            val p = primary.getOrNull(idx) ?: return@let
            val x = px(p.x)
            drawLine(
                guideColor.copy(alpha = 0.65f),
                Offset(x, top),
                Offset(x, bottom),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
            )
            for (s in series) {
                val q = s.points.minByOrNull { abs(it.x - p.x) } ?: continue
                val center = Offset(px(q.x), py(q.x, q.y))
                drawCircle(s.color.copy(alpha = 0.22f), 9.5.dp.toPx(), center)
                drawCircle(surface, 5.2.dp.toPx(), center)
                drawCircle(s.color, 3.8.dp.toPx(), center)
            }
        }
    }
}

/** Moves at once and settles slowly, so a switch answers the tap without a lag. */
internal val MorphEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** Labels during a morph: the old ones gone by the middle, the new ones in after it, never stacked. */
internal fun fadeOutAlpha(t: Float) = (1f - t * 2.5f).coerceIn(0f, 1f)
internal fun fadeInAlpha(t: Float) = ((t - 0.35f) / 0.65f).coerceIn(0f, 1f)

/**
 * What one draw of a chart showed, on a 0..1 square: the main line's shape, the axis texts and the
 * background. The next data morphs out of it. [gutter] is filled in by the draw that used it.
 */
internal class ChartFrame(
    val shape: List<Pair<Float, Float>>,
    val yTexts: List<String>,
    val xTexts: List<String>,
    val yLayouts: List<TextLayoutResult> = emptyList(),
    val xLayouts: List<TextLayoutResult> = emptyList(),
    val targetLayout: TextLayoutResult? = null,
    val band: Pair<Float, Float>? = null,
    val target: Float? = null,
    val targetLabel: String? = null,
) {
    val maxYWidth: Int = yLayouts.maxOfOrNull { it.size.width } ?: 0
    var gutter = 0f

    /** The line's height at [x] across the plot, straight between its points and flat past its ends. */
    fun heightAt(x: Float): Float? {
        if (shape.isEmpty()) return null
        if (x <= shape.first().first) return shape.first().second
        if (x >= shape.last().first) return shape.last().second
        val i = shape.indexOfFirst { it.first >= x }
        val (x0, y0) = shape[i - 1]
        val (x1, y1) = shape[i]
        return if (x1 == x0) y1 else y0 + (y1 - y0) * (x - x0) / (x1 - x0)
    }
}

private fun nearestIndex(points: List<ChartPoint>, x: Float, bounds: FloatArray, minX: Long, maxX: Long): Int? {
    if (points.isEmpty()) return null
    if (maxX == minX) return points.lastIndex
    val fraction = ((x - bounds[0]) / (bounds[1] - bounds[0]).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val target = minX + (fraction * (maxX - minX)).toLong()
    return points.indices.minByOrNull { abs(points[it].x - target) }
}

/** Axis-free monotone-cubic sparkline with a bounded reveal; respects Reduced Motion. */
@Composable
fun Sparkline(values: List<Long>, color: Color, modifier: Modifier = Modifier, animate: Boolean = false) {
    if (values.size < 2) return
    val reducedMotion = rememberReducedMotion()
    val shouldAnimate = animate && !reducedMotion
    val reveal = remember { Animatable(if (shouldAnimate) 0f else 1f) }
    LaunchedEffect(values, shouldAnimate) {
        if (shouldAnimate) {
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
        } else {
            reveal.snapTo(1f)
        }
    }
    Canvas(modifier) {
        val min = values.min()
        val max = values.max()
        val span = (max - min).takeIf { it != 0L } ?: 1L
        val padY = 2.dp.toPx().coerceAtMost(size.height * 0.15f)
        val innerH = (size.height - padY * 2).coerceAtLeast(1f)
        val step = size.width / (values.size - 1)
        val coords = values.mapIndexed { i, v ->
            val x = i * step
            val y = padY + innerH * (1f - (v - min).toFloat() / span)
            Offset(x, y)
        }
        val path = buildMonotoneCubicPath(coords)
        val area = Path().apply {
            addPath(path)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        clipRect(right = size.width * reveal.value + 6.dp.toPx()) {
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.24f), color.copy(alpha = 0f))))
            drawPath(path, color, style = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        if (reveal.value >= 1f) {
            val end = coords.last()
            drawCircle(color.copy(alpha = 0.16f), 5.dp.toPx(), end)
            drawCircle(color, 2.8.dp.toPx(), end)
        }
    }
}

enum class ChartRange(val label: String, val days: Long?) {
    M3("3月", 92), H6("半年", 183), Y1("1年", 366), ALL("全部", null);

    fun <T> filter(items: List<T>, at: (T) -> Long, now: Long = AppClock.millis()): List<T> {
        val d = days ?: return items
        val cutoff = now - d * 24 * 3600 * 1000
        return items.filter { at(it) >= cutoff }
    }
}

@Composable
fun RangeChips(selected: ChartRange, onSelect: (ChartRange) -> Unit, modifier: Modifier = Modifier) {
    SegmentedControl(ChartRange.entries, selected, { it.label }, onSelect, modifier, style = SegmentStyle.TINT, height = 32.dp)
}
