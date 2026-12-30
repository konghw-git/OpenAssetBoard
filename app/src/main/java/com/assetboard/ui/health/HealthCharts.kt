package com.assetboard.ui.health

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.assetboard.data.BodyMeasurement
import com.assetboard.data.HealthProfile
import com.assetboard.domain.Dates
import com.assetboard.domain.health.Health
import com.assetboard.domain.health.HealthTrend
import com.assetboard.ui.components.ChartPoint
import com.assetboard.ui.components.ChartSeries
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.theme.AppTheme
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToLong

/** The three lines the health page can draw. Values are Long: grams, bp, and BMI × 100. */
enum class HealthMetric(val label: String, val unit: String) {
    WEIGHT("体重", "kg"), FAT("体脂率", "%"), BMI("BMI", "");

    fun value(m: BodyMeasurement, heightMm: Int?): Long? = when (this) {
        WEIGHT -> m.weightG
        FAT -> m.bodyFatBp?.toLong()
        BMI -> heightMm?.let { Health.bmi(m.weightG, it) }?.let { (it * 100).roundToLong() }
    }

    fun format(v: Long): String = when (this) {
        WEIGHT -> Health.kg(v)
        FAT -> Health.percent(v.toInt())
        BMI -> String.format(Locale.US, "%.1f", v / 100.0)
    }

    /** The difference between two values, signed, in this metric's own unit (kg, points, BMI). */
    fun formatDelta(d: Long): String = when (this) {
        WEIGHT -> Health.kgDelta(d)
        FAT -> Health.bpDelta(d.toInt())
        BMI -> (if (d < 0) "−" else if (d > 0) "+" else "") + String.format(Locale.US, "%.1f", abs(d) / 100.0)
    }

    /** A body fat change is in percentage points, never "%" of itself. */
    fun deltaWithUnit(d: Long): String = when (this) {
        WEIGHT -> formatDelta(d) + " kg"
        FAT -> formatDelta(d) + " 个百分点"
        BMI -> formatDelta(d)
    }

    fun withUnit(text: String): String = when (this) {
        WEIGHT -> "$text kg"
        FAT -> "$text%"
        BMI -> text
    }

    /** Editorial accent per metric: calm ocean blue for weight, warm amber for body fat, emerald for BMI. */
    @Composable
    fun accentColor(): Color {
        val cs = MaterialTheme.colorScheme
        return when (this) {
            WEIGHT -> cs.tertiary
            FAT -> cs.secondary
            BMI -> cs.primary
        }
    }

    /** Subtle complementary tone for the 7-day moving average dashed curve. */
    @Composable
    fun averageColor(): Color {
        val cs = MaterialTheme.colorScheme
        return when (this) {
            WEIGHT -> cs.primary
            FAT -> cs.tertiary
            BMI -> cs.secondary
        }
    }
}

enum class HealthRange(val label: String, val days: Long?) {
    D30("30天", 30), D90("90天", 90), Y1("1年", 365), ALL("全部", null)
}

/** What [HealthTrendChart] (and [com.assetboard.ui.components.LineChart]) is handed for one metric and one period. */
class HealthChart(
    /** The original line first, then the moving average as a dashed series when there is one. */
    val series: List<ChartSeries>,
    /** The records behind the first series, in its order, so a selected index maps back to a day. */
    val records: List<BodyMeasurement>,
    val target: Long?,
    val targetLabel: String?,
    val band: LongRange?,
)

fun dateX(date: String): Long = HealthTrend.measurementAt(BodyMeasurement("", date, 0, 0, null, null, 0, 0))

/**
 * The series for [metric] over [points]. The moving average is one dashed line over the same
 * days, its windows reaching back into [history] before the period. Target and band are plain
 * values for the chart's background, never series: a series would be scrubbed and would stretch
 * the y range.
 */
fun healthChart(
    metric: HealthMetric,
    points: List<BodyMeasurement>,
    profile: HealthProfile?,
    line: Color,
    average: Color,
    history: List<BodyMeasurement> = points,
): HealthChart {
    val height = profile?.heightMm
    val records = points.filter { metric.value(it, height) != null }
    val main = ChartSeries(records.map { ChartPoint(dateX(it.date), metric.value(it, height)!!) }, line, fill = true)
    val runs = HealthTrend.movingAverage(points, history) { metric.value(it, height) }
        .takeIf { it.isNotEmpty() }
        ?.let { avg -> listOf(ChartSeries(avg.map { (d, v) -> ChartPoint(dateX(d), v) }, average.copy(alpha = 0.80f), dashed = true)) }
        .orEmpty()
    val (target, label, band) = when (metric) {
        HealthMetric.WEIGHT -> if (profile == null) Triple(null, null, null) else {
            val t = Health.targetWeightG(profile.heightMm, profile.targetWeightG)
            Triple(t, "目标 ${Health.kg(t)}", Health.healthyRangeG(profile.heightMm))
        }
        HealthMetric.BMI -> if (profile == null) Triple(null, null, null) else {
            val t = Health.bmi(Health.targetWeightG(profile.heightMm, profile.targetWeightG), profile.heightMm)!!.let { (it * 100).roundToLong() }
            Triple(t, "目标 ${metric.format(t)}", (Health.BMI_LOW * 100).roundToLong() until (Health.BMI_HIGH * 100).roundToLong())
        }
        HealthMetric.FAT -> {
            val last = points.lastOrNull()
            val age = if (profile != null && last != null) Health.ageOn(LocalDate.parse(profile.birthDate), LocalDate.parse(last.date)) else null
            val std = if (profile != null && age != null) Health.fatStandard(profile.sex, age) else null
            Triple(null, null, std?.let { (lo, hi) -> lo.toLong() until hi.toLong() })
        }
    }
    return HealthChart(listOf(main) + runs, records, target, label, band)
}

private class HealthMorphFrame(
    val shape: List<Pair<Float, Float>>,
    val yTexts: List<String>,
    val xTexts: List<String>,
    val band: Pair<Float, Float>? = null,
    val target: Float? = null,
    val targetLabel: String? = null,
) {
    var gutter = 0f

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

/**
 * Smooth monotone cubic Bezier health trend chart with >=11sp tabular axes, frosted floating
 * callout bubble, tactile haptic scrubbing, and full [rememberReducedMotion] compliance.
 */
@Composable
fun HealthTrendChart(
    chart: HealthChart,
    metric: HealthMetric,
    heightMm: Int?,
    modifier: Modifier = Modifier,
    onSelect: (Int?) -> Unit = {},
) {
    val measurer = rememberTextMeasurer()
    val haptic = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val grid = AppTheme.extra.chartGrid
    val labelColor = cs.onSurfaceVariant
    val surface = cs.surfaceContainer
    val targetColor = cs.tertiary
    val bandColor = cs.primary.copy(alpha = if (dark) 0.11f else 0.075f)
    val axisStyle = TextStyle(fontSize = 11.sp, color = labelColor, fontFeatureSettings = "tnum")
    val bubbleStyle = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = cs.onSurface,
        fontFeatureSettings = "tnum",
    )

    val series = chart.series
    var selected by remember(series) { mutableStateOf<Int?>(null) }
    val reveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) reveal.snapTo(1f)
        else reveal.animateTo(1f, tween(Motion.LONG, easing = Motion.Emphasized))
    }

    val last = remember { arrayOfNulls<HealthMorphFrame>(1) }
    val change = remember(series, chart.band, chart.target) { Any() }
    val from = remember(change) { if (reducedMotion) null else last[0] }
    val morph = remember(change) { Animatable(if (from == null || reducedMotion) 1f else 0f) }
    LaunchedEffect(morph, reducedMotion) {
        if (reducedMotion) morph.snapTo(1f)
        else morph.animateTo(1f, tween(Motion.LONG, easing = Motion.Decelerate))
    }

    val plotBounds = remember { floatArrayOf(0f, 1f) }
    val primary = series.firstOrNull()?.points.orEmpty()
    val allPoints = series.flatMap { it.points }
    if (allPoints.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text("还没有数据", style = MaterialTheme.typography.bodyMedium, color = labelColor)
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
        val pad = (maxY - minY) / 7
        minY -= pad
        maxY += pad
    }
    fun nx(x: Long): Float = if (maxX == minX) 0.5f else (x - minX).toFloat() / (maxX - minX).toFloat()
    fun ny(y: Long): Float = (y - minY).toFloat() / (maxY - minY).toFloat()

    val frame = HealthMorphFrame(
        shape = primary.map { nx(it.x) to ny(it.y) },
        yTexts = (0..3).map { i -> metric.format(minY + (maxY - minY) * i / 3) },
        xTexts = listOfNotNull(Dates.axis(minX), Dates.axis(maxX).takeIf { maxX != minX }),
        band = chart.band?.let { ny(it.first).coerceIn(0f, 1f) to ny(it.last).coerceIn(0f, 1f) }
            ?.takeIf { it.second > it.first },
        target = chart.target?.takeIf { it in minY..maxY }?.let(::ny),
        targetLabel = chart.targetLabel,
    )
    SideEffect { last[0] = frame }

    fun updateSelection(next: Int?, tickHaptic: Boolean) {
        if (next != selected) {
            if (tickHaptic && next != null) {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
            selected = next
            onSelect(next)
        }
    }

    Canvas(
        modifier
            .pointerInput(series) {
                detectTapGestures { offset ->
                    val hit = nearestPointIndex(primary, offset.x, plotBounds, minX, maxX)
                    val next = if (hit == selected) null else hit
                    updateSelection(next, tickHaptic = next != null)
                }
            }
            .pointerInput(series) {
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        val hit = nearestPointIndex(primary, startOffset.x, plotBounds, minX, maxX)
                        updateSelection(hit, tickHaptic = true)
                    },
                    onDragEnd = {},
                    onDragCancel = {},
                ) { change, _ ->
                    val hit = nearestPointIndex(primary, change.position.x, plotBounds, minX, maxX)
                    updateSelection(hit, tickHaptic = true)
                }
            },
    ) {
        val t = morph.value
        val old = from?.takeIf { t < 1f }
        val top = 10.dp.toPx()
        val bottom = size.height - 22.dp.toPx()
        val yLabels = frame.yTexts.map { measurer.measure(it, axisStyle) }
        frame.gutter = yLabels.maxOf { it.size.width } + 10.dp.toPx()
        val gutter = if (old != null) old.gutter + (frame.gutter - old.gutter) * t else frame.gutter
        val inset = 6.dp.toPx()
        val left = inset
        val right = (size.width - gutter).coerceAtLeast(left + 1f)
        plotBounds[0] = left
        plotBounds[1] = right

        fun sx(n: Float): Float = left + (right - left) * n
        fun sy(n: Float): Float = bottom - (bottom - top) * n
        fun px(x: Long): Float = sx(nx(x))
        fun py(x: Long, y: Long): Float {
            val n = ny(y)
            val start = old?.heightAt(nx(x)) ?: return sy(n)
            return sy(start + (n - start) * t)
        }

        val outAlpha = (1f - t * 2.5f).coerceIn(0f, 1f)
        val inAlpha = ((t - 0.35f) / 0.65f).coerceIn(0f, 1f)

        // Horizontal quarter guides & >=11sp tabular y-axis labels.
        for (i in 0..3) {
            val y = sy(i / 3f)
            drawLine(
                grid,
                Offset(0f, y),
                Offset(right + inset, y),
                strokeWidth = 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
            )
            if (old != null) {
                val o = measurer.measure(old.yTexts[i], axisStyle)
                drawText(o, topLeft = Offset(size.width - o.size.width, y - o.size.height / 2f), alpha = outAlpha)
            }
            val l = yLabels[i]
            drawText(
                l,
                topLeft = Offset(size.width - l.size.width, y - l.size.height / 2f),
                alpha = if (old != null) inAlpha else 1f,
            )
        }

        fun drawXLabels(texts: List<String>, alpha: Float) {
            texts.getOrNull(0)?.let {
                drawText(measurer.measure(it, axisStyle), topLeft = Offset(0f, bottom + 5.dp.toPx()), alpha = alpha)
            }
            texts.getOrNull(1)?.let {
                val l = measurer.measure(it, axisStyle)
                drawText(l, topLeft = Offset(right - l.size.width, bottom + 5.dp.toPx()), alpha = alpha)
            }
        }
        if (old != null && old.xTexts != frame.xTexts) {
            drawXLabels(old.xTexts, outAlpha)
            drawXLabels(frame.xTexts, inAlpha)
        } else {
            drawXLabels(frame.xTexts, 1f)
        }

        // Healthy range band & target reference line.
        fun drawBackground(f: HealthMorphFrame, alpha: Float) {
            f.band?.let { (lo, hi) ->
                drawRect(
                    bandColor.copy(alpha = bandColor.alpha * alpha),
                    topLeft = Offset(left - inset, sy(hi)),
                    size = Size(right - left + inset * 2, sy(lo) - sy(hi)),
                )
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
                f.targetLabel?.let {
                    val layout = measurer.measure(it, axisStyle.copy(color = targetColor))
                    val above = y - layout.size.height - 2.dp.toPx()
                    drawText(
                        layout,
                        topLeft = Offset(
                            right - layout.size.width - 2.dp.toPx(),
                            if (above >= top) above else y + 2.dp.toPx(),
                        ),
                        alpha = alpha,
                    )
                }
            }
        }
        if (old != null) drawBackground(old, 1f - t)
        drawBackground(frame, if (old != null) t else 1f)

        // Smooth monotone cubic curves + gradient area fill.
        clipRect(right = left + (right - left) * reveal.value + inset) {
            for (s in series.asReversed()) {
                val pts = s.points
                if (pts.isEmpty()) continue
                val coords = pts.map { Offset(px(it.x), py(it.x, it.y)) }
                if (coords.size == 1) {
                    drawCircle(s.color.copy(alpha = 0.18f), 7.dp.toPx(), coords[0])
                    drawCircle(s.color, 4.dp.toPx(), coords[0])
                    continue
                }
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
                            0f to s.color.copy(alpha = if (dark) 0.28f else 0.22f),
                            0.75f to s.color.copy(alpha = 0.04f),
                            1f to Color.Transparent,
                            startY = top,
                            endY = bottom,
                        ),
                    )
                }
                drawPath(
                    path = path,
                    color = s.color,
                    style = Stroke(
                        width = if (s.dashed) 1.9.dp.toPx() else 2.35.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 6.dp.toPx())) else null,
                    ),
                )
                if (coords.size <= 24 && !s.dashed) {
                    for (c in coords) {
                        drawCircle(surface, 3.2.dp.toPx(), c)
                        drawCircle(s.color, 3.2.dp.toPx(), c, style = Stroke(1.6.dp.toPx()))
                    }
                } else if (!s.dashed && reveal.value >= 0.9f) {
                    val end = coords.last()
                    drawCircle(s.color.copy(alpha = 0.20f), 7.dp.toPx(), end)
                    drawCircle(s.color, 3.6.dp.toPx(), end)
                }
            }
        }

        // Scrubbing guide line, highlighted point halos, and frosted floating callout pill.
        selected?.let { idx ->
            val p = primary.getOrNull(idx) ?: return@let
            val record = chart.records.getOrNull(idx)
            val x = px(p.x)
            val y = py(p.x, p.y)
            val accent = series.first().color

            drawLine(
                accent.copy(alpha = 0.45f),
                Offset(x, top),
                Offset(x, bottom),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
            )
            for (s in series) {
                val q = s.points.minByOrNull { abs(it.x - p.x) } ?: continue
                val c = Offset(px(q.x), py(q.x, q.y))
                drawCircle(s.color.copy(alpha = 0.24f), 8.5.dp.toPx(), c)
                drawCircle(surface, 5.2.dp.toPx(), c)
                drawCircle(s.color, 3.8.dp.toPx(), c)
            }

            if (record != null) {
                val valNum = metric.value(record, heightMm)
                if (valNum != null) {
                    val bubbleText = "${dayLabel(record.date)} · ${metric.withUnit(metric.format(valNum))}"
                    val measured = measurer.measure(bubbleText, bubbleStyle)
                    val padH = 9.dp.toPx()
                    val padV = 4.5.dp.toPx()
                    val bw = measured.size.width + padH * 2
                    val bh = measured.size.height + padV * 2
                    val bx = (x - bw / 2f).coerceIn(0f, (right - bw).coerceAtLeast(0f))
                    val aboveY = y - bh - 11.dp.toPx()
                    val by = if (aboveY >= 0f) aboveY else (y + 11.dp.toPx()).coerceAtMost(bottom - bh)
                    val cr = CornerRadius(bh / 2f, bh / 2f)
                    val bubbleFill = if (dark) Color(0xEB1E2D27) else Color(0xF5FFFFFF)

                    drawRoundRect(
                        color = Color.Black.copy(alpha = if (dark) 0.35f else 0.10f),
                        topLeft = Offset(bx, by + 1.5.dp.toPx()),
                        size = Size(bw, bh),
                        cornerRadius = cr,
                    )
                    drawRoundRect(
                        color = bubbleFill,
                        topLeft = Offset(bx, by),
                        size = Size(bw, bh),
                        cornerRadius = cr,
                    )
                    drawRoundRect(
                        color = accent.copy(alpha = if (dark) 0.55f else 0.40f),
                        topLeft = Offset(bx, by),
                        size = Size(bw, bh),
                        cornerRadius = cr,
                        style = Stroke(width = 0.85.dp.toPx()),
                    )
                    drawText(
                        measured,
                        topLeft = Offset(bx + padH, by + padV),
                    )
                }
            }
        }
    }
}

/**
 * Fritsch–Carlson monotone cubic Hermite interpolation so adjacent weigh-ins connect smoothly
 * without ever overshooting local extrema.
 */
internal fun buildMonotoneCubicPath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points[0].x, points[0].y)
    if (points.size == 1) return path
    if (points.size == 2) {
        path.lineTo(points[1].x, points[1].y)
        return path
    }

    val n = points.size
    val dx = FloatArray(n - 1)
    val dy = FloatArray(n - 1)
    val secants = FloatArray(n - 1)
    for (i in 0 until n - 1) {
        dx[i] = points[i + 1].x - points[i].x
        dy[i] = points[i + 1].y - points[i].y
        secants[i] = if (abs(dx[i]) < 0.001f) 0f else dy[i] / dx[i]
    }

    val tangents = FloatArray(n)
    tangents[0] = secants[0]
    tangents[n - 1] = secants[n - 2]
    for (i in 1 until n - 1) {
        val m0 = secants[i - 1]
        val m1 = secants[i]
        tangents[i] = if (m0 * m1 <= 0f) 0f else (m0 + m1) * 0.5f
    }

    for (i in 0 until n - 1) {
        val d = secants[i]
        if (abs(d) < 1e-5f) {
            tangents[i] = 0f
            tangents[i + 1] = 0f
        } else {
            val a = tangents[i] / d
            val b = tangents[i + 1] / d
            val h = hypot(a, b)
            if (h > 3f) {
                val tau = 3f / h
                tangents[i] = tau * a * d
                tangents[i + 1] = tau * b * d
            }
        }
    }

    for (i in 0 until n - 1) {
        val p0 = points[i]
        val p1 = points[i + 1]
        val h = dx[i]
        if (abs(h) < 0.5f) {
            path.lineTo(p1.x, p1.y)
        } else {
            val third = h / 3f
            path.cubicTo(
                p0.x + third,
                p0.y + tangents[i] * third,
                p1.x - third,
                p1.y - tangents[i + 1] * third,
                p1.x,
                p1.y,
            )
        }
    }
    return path
}

private fun nearestPointIndex(
    points: List<ChartPoint>,
    x: Float,
    bounds: FloatArray,
    minX: Long,
    maxX: Long,
): Int? {
    if (points.isEmpty()) return null
    if (maxX == minX) return points.lastIndex
    val fraction = ((x - bounds[0]) / (bounds[1] - bounds[0]).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val target = minX + (fraction * (maxX - minX)).toLong()
    return points.indices.minByOrNull { abs(points[it].x - target) }
}
