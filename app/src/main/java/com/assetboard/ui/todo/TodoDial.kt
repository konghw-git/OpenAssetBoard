package com.assetboard.ui.todo

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.assetboard.data.TodoData
import com.assetboard.domain.Habit
import com.assetboard.domain.todo.TodoView
import com.assetboard.domain.todo.TodoViews
import com.assetboard.ui.components.LocalAmbient
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.iconVector
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rim
import com.assetboard.ui.components.tint
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import java.time.LocalDate
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val GAP_DEG = 2.4f

/**
 * The five smart views as one ring of curved segments with Today anchored at 12 o'clock and
 * the new-todo button in the middle. Every segment label stays upright and horizontal for effortless
 * Chinese reading while keeping its position along the dial; tapping picks the segment under it.
 */
@Composable
internal fun ViewRing(
    d: TodoData?,
    today: LocalDate,
    selected: String,
    doneToday: Int,
    totalToday: Int,
    composing: Boolean,
    onSelect: (String) -> Unit,
    onHub: () -> Unit,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    val outer = size / 2
    val band = outer * 0.46f
    val inner = outer - band
    val spin = 0f

    // Play the ring entrance once per saved screen state instead of re-spinning whenever
    // the ring scrolls off-screen and back into the LazyColumn viewport.
    var entered by rememberSaveable { mutableStateOf(false) }
    val grow = remember { Animatable(if (entered || reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            entered = true
            grow.snapTo(1f)
        } else if (!entered) {
            entered = true
            grow.animateTo(1f, Motion.soft())
        } else {
            grow.snapTo(1f)
        }
    }

    var pressedIndex by remember { mutableStateOf<Int?>(null) }
    val fills = viewOrder.map { v ->
        animateFloatAsState(
            if (selected == ViewKey.of(v)) 1f else 0f,
            if (reducedMotion) snap() else tween(Motion.MEDIUM, easing = Motion.Emphasized),
            label = "fill",
        ).value
    }
    val presses = viewOrder.indices.map { i ->
        animateFloatAsState(
            if (pressedIndex == i) 1f else 0f,
            if (reducedMotion) snap() else Motion.snappy(),
            label = "sectorPress",
        ).value
    }
    val base = cs.surfaceContainer
    val dark = cs.background.luminance() < 0.5f
    val shade = Color.Black.copy(alpha = if (dark) 0.14f else 0.05f)
    // On a page with colour behind it the wedges are glass too.
    val glassy = if (LocalAmbient.current != null) glass else null
    val latestOnSelect by rememberUpdatedState(onSelect)

    Box(
        modifier
            .size(size)
            .graphicsLayer {
                val p = grow.value
                val k = 0.90f + 0.10f * p
                scaleX = k
                scaleY = k
                alpha = p.coerceIn(0f, 1f)
                rotationZ = (1f - p) * -10f
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .size(size)
                .pointerInput(size) {
                    fun sectorAt(p: Offset): Int? {
                        val c = Offset(this.size.width / 2f, this.size.height / 2f)
                        val dist = (p - c).getDistance()
                        if (dist < inner.toPx() || dist > outer.toPx() + 6.dp.toPx()) return null
                        val deg = Math.toDegrees(atan2((p.y - c.y).toDouble(), (p.x - c.x).toDouble())).toFloat()
                        return (((deg - (-126f + spin)) % 360f + 360f) % 360f / 72f).toInt().coerceIn(0, 4)
                    }
                    detectTapGestures(
                        onPress = { p ->
                            val hit = sectorAt(p)
                            pressedIndex = hit
                            try {
                                tryAwaitRelease()
                            } finally {
                                pressedIndex = null
                            }
                        },
                        onTap = { p ->
                            val hit = sectorAt(p) ?: return@detectTapGestures
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            latestOnSelect(ViewKey.of(viewOrder[hit]))
                        },
                    )
                },
        ) {
            val c = center
            val r = inner.toPx()
            viewOrder.forEachIndexed { i, v ->
                val style = viewStyles.getValue(v)
                val start = -126f + 72f * i + spin + GAP_DEG / 2
                val pop = 4.dp.toPx() * fills[i] - 1.8.dp.toPx() * presses[i]
                val path = sectorPath(c, r, outer.toPx() - 4.dp.toPx() + pop, start, 72f - GAP_DEG, 7.5.dp.toPx())
                translate(top = 1.5.dp.toPx()) { drawPath(path, shade) }
                if (glassy != null) {
                    drawPath(path, glassy.fill)
                    rim(path, glassy)
                } else {
                    drawPath(path, base)
                }
                if (fills[i] > 0f) {
                    drawPath(
                        path,
                        Brush.linearGradient(
                            listOf(style.start, style.end),
                            start = Offset.Zero,
                            end = Offset(this.size.width, this.size.height),
                        ),
                        alpha = fills[i],
                    )
                }
                if (presses[i] > 0.01f) {
                    drawPath(
                        path,
                        if (fills[i] > 0.5f) Color.White.copy(alpha = 0.12f * presses[i])
                        else style.start.copy(alpha = (if (dark) 0.22f else 0.12f) * presses[i]),
                    )
                }
            }
        }
        viewOrder.forEachIndexed { i, v ->
            val key = ViewKey.of(v)
            SegmentLabel(
                v = v,
                d = d,
                today = today,
                fill = fills[i],
                modifier = Modifier
                    .offset {
                        val mid = Math.toRadians((-90.0 + 72.0 * i + spin))
                        val rr = (inner + band * 0.5f + 1.5.dp * fills[i] - 0.8.dp * presses[i]).toPx()
                        IntOffset((rr * cos(mid)).roundToInt(), (rr * sin(mid)).roundToInt())
                    }
                    .graphicsLayer {
                        val s = 1f - 0.055f * presses[i]
                        scaleX = s
                        scaleY = s
                    }
                    .semantics {
                        contentDescription = v.label
                        role = Role.Tab
                        this.selected = selected == key
                        onClick {
                            latestOnSelect(key)
                            true
                        }
                    },
            )
        }
        DialHub(doneToday, totalToday, composing, Modifier.size(inner * 2 - 6.dp), onHub)
    }
}

/** An annular sector from [start] through [sweep] degrees, its four corners rounded by [corner]. */
private fun sectorPath(c: Offset, r: Float, rr: Float, start: Float, sweep: Float, corner: Float): Path {
    fun pt(radius: Float, deg: Float): Offset {
        val a = Math.toRadians(deg.toDouble())
        return Offset(c.x + radius * cos(a).toFloat(), c.y + radius * sin(a).toFloat())
    }
    val end = start + sweep
    val dOut = Math.toDegrees((corner / rr).toDouble()).toFloat()
    val dIn = Math.toDegrees((corner / r).toDouble()).toFloat()
    val outerRect = Rect(c, rr)
    val innerRect = Rect(c, r)
    return Path().apply {
        pt(rr - corner, start).let { moveTo(it.x, it.y) }
        pt(rr, start).let { k -> pt(rr, start + dOut).let { e -> quadraticTo(k.x, k.y, e.x, e.y) } }
        arcTo(outerRect, start + dOut, sweep - 2 * dOut, false)
        pt(rr, end).let { k -> pt(rr - corner, end).let { e -> quadraticTo(k.x, k.y, e.x, e.y) } }
        pt(r + corner, end).let { lineTo(it.x, it.y) }
        pt(r, end).let { k -> pt(r, end - dIn).let { e -> quadraticTo(k.x, k.y, e.x, e.y) } }
        arcTo(innerRect, end - dIn, -(sweep - 2 * dIn), false)
        pt(r, start).let { k -> pt(r + corner, start).let { e -> quadraticTo(k.x, k.y, e.x, e.y) } }
        close()
    }
}

/** Upright horizontal icon, tabular count and Chinese view label centered in its sector. */
@Composable
private fun SegmentLabel(v: TodoView, d: TodoData?, today: LocalDate, fill: Float, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val style = viewStyles.getValue(v)
    val n = remember(v, d, today) { d?.let { TodoViews.count(v, it.todos, today) } ?: 0 }
    val overdue = remember(v, d, today) {
        v == TodoView.TODAY && d != null && d.todos.any { TodoViews.isOpen(it) && TodoViews.isOverdue(it, today) }
    }
    val iconUnselected = if (dark) lerp(style.start, Color.White, 0.22f) else style.end
    val fg = lerp(cs.onSurface, Color.White, fill)
    // Line boxes trimmed to the glyphs, so the two lines sit compactly in the middle of the band.
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(style.icon, null, tint = lerp(iconUnselected, Color.White, fill), modifier = Modifier.size(14.dp))
            if (v != TodoView.LOGBOOK) {
                Spacer(Modifier.width(3.dp))
                AnimatedContent(
                    n,
                    transitionSpec = {
                        if (reducedMotion) EnterTransition.None togetherWith ExitTransition.None
                        else fadeIn(tween(Motion.SHORT)) togetherWith fadeOut(tween(Motion.SHORT))
                    },
                    label = "count",
                ) { count ->
                    Text(
                        count.toString(),
                        fontSize = ringSp(13f),
                        fontWeight = FontWeight.Bold,
                        color = fg,
                        style = TightTabularLines,
                    )
                }
            }
            if (overdue) {
                Spacer(Modifier.width(2.5.dp))
                Box(Modifier.size(6.dp).clip(CircleShape).background(if (fill > 0.5f) Color.White else cs.error))
            }
        }
        Text(
            ringLabel(v),
            fontSize = ringSp(11f),
            fontWeight = if (fill > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
            color = lerp(cs.onSurfaceVariant, Color.White.copy(alpha = 0.94f), fill),
            maxLines = 1,
            softWrap = false,
            style = TightLines,
        )
    }
}

private val TightLines = TextStyle(
    lineHeight = 1.em,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

private val TightTabularLines = TightLines.merge(NumberStyle)

/** Two characters, the same weight as the others; the full name stays in the content description. */
private fun ringLabel(v: TodoView): String = if (v == TodoView.SOMEDAY) "以后" else v.label

/** Text inside the ring's fixed geometry follows the system font size only up to 1.15×. */
@Composable
private fun ringSp(value: Float): TextUnit {
    val scale = LocalDensity.current.fontScale
    return (value * minOf(scale, MAX_RING_FONT_SCALE) / scale).sp
}

private const val MAX_RING_FONT_SCALE = 1.15f

/**
 * The middle of the ring: the new-todo button, in the same gradient as the other tabs' main
 * actions. Its outer ring is today's progress; the + turns into × while the field is open.
 */
@Composable
internal fun DialHub(done: Int, total: Int, open: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = AppTheme.extra
    val reducedMotion = rememberReducedMotion()
    val shown by animateFloatAsState(
        if (total == 0) 0f else done.toFloat() / total,
        if (reducedMotion) snap() else tween(Motion.LONG, easing = Motion.Emphasized),
        label = "progress",
    )
    val turn by animateFloatAsState(
        if (open) 45f else 0f,
        if (reducedMotion) snap() else Motion.snappy(),
        label = "turn",
    )
    val source = remember { MutableInteractionSource() }
    val track = cs.outlineVariant.copy(alpha = 0.72f)
    val accent = cs.primary
    Box(
        modifier
            .pressScale(source, 0.91f)
            .drawBehind {
                val stroke = 4.dp.toPx()
                val inset = stroke / 2
                val arc = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                if (shown > 0f) {
                    drawArc(
                        Brush.sweepGradient(listOf(accent.copy(alpha = 0.65f), accent, accent.copy(alpha = 0.65f))),
                        -90f,
                        360f * shown,
                        false,
                        Offset(inset, inset),
                        arc,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            }
            .padding(8.dp)
            .shadow(12.dp, CircleShape, ambientColor = extra.heroStart, spotColor = extra.heroStart)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(extra.heroEnd, extra.heroMid, extra.heroStart)))
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent), endY = size.height * 0.55f))
            }
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Rounded.Add,
                if (open) "收起新待办" else "新待办",
                tint = extra.onHero,
                modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = turn },
            )
            AnimatedContent(
                if (open) "收起" else "新待办",
                transitionSpec = {
                    if (reducedMotion) EnterTransition.None togetherWith ExitTransition.None
                    else fadeIn(tween(Motion.SHORT)) togetherWith fadeOut(tween(Motion.SHORT))
                },
                label = "hubLabel",
            ) { label ->
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = extra.onHero.copy(alpha = 0.92f),
                    maxLines = 1,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- the habit battery

/**
 * The daily habits as the cells of an upright Liquid Glass battery. Each tap charges a cell; holding
 * one floats its rubric beside the battery until the finger lifts. A rest day taken before rest days
 * were retired ([skipped]) still takes its cell out of the count. The battery's positive terminal
 * cap doubles as the 每日/满格 customize button ([onCustomize]) and lights up solid primary when full.
 */
@Composable
internal fun HabitBattery(
    habits: List<Habit>,
    checked: Set<String>,
    onToggle: (Habit) -> Unit,
    onCustomize: () -> Unit,
    modifier: Modifier = Modifier,
    skipped: Set<String> = emptySet(),
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val glassStyle = glass
    val level = habits.count { it.key in checked }
    val total = habits.count { it.key !in skipped || it.key in checked }
    val full = total > 0 && level == total
    val body = RoundedCornerShape(18.dp)
    val bodyTint = if (full) cs.primary.copy(alpha = if (dark) 0.10f else 0.05f) else Color.Unspecified
    val rimColor = if (full) cs.primary.copy(alpha = if (dark) 0.62f else 0.52f) else glassStyle.cardOutline

    BoxWithConstraints(modifier) {
        val count = habits.size.coerceAtLeast(1)
        val availForCells = maxHeight - 22.dp - 8.dp - (3.dp * (count - 1).coerceAtLeast(0))
        val perCell = availForCells / count
        val labelFontSize = if (perCell < 24.dp) 11.5.sp else 12.5.sp

        Column(Modifier.matchParentSize()) {
            Spacer(Modifier.height(22.dp))
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .glass(body, glassStyle, tint = bodyTint)
                    .clip(body)
                    .then(
                        if (full) Modifier.border(1.dp, rimColor, body) else Modifier,
                    )
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
            ) {
                habits.forEach { h ->
                    key(h.key) {
                        val on = h.key in checked
                        HabitCell(
                            h = h,
                            on = on,
                            rest = !on && h.key in skipped,
                            labelFontSize = labelFontSize,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .fillMaxWidth()
                                .height(MaxCell),
                        ) { onToggle(h) }
                    }
                }
            }
        }
        BatteryCapButton(
            full = full,
            rimColor = rimColor,
            onClick = onCustomize,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(min = 88.dp)
                .layout { measurable, constraints ->
                    val capTouchH = 48.dp.roundToPx()
                    val safeBottomH = 26.dp.roundToPx()
                    val p = measurable.measure(
                        constraints.copy(minHeight = capTouchH, maxHeight = capTouchH),
                    )
                    layout(p.width, safeBottomH) {
                        p.placeRelative(0, safeBottomH - capTouchH)
                    }
                },
        )
    }
}

/** The tallest a battery cell gets, when there are only a few. */
private val MaxCell = 44.dp

/**
 * The battery's positive terminal cap, flush with the top edge of the glass shell: tapping opens
 * the habit editor ([onClick]). Lights up solid primary when every active habit is checked ([full]).
 */
@Composable
private fun BatteryCapButton(
    full: Boolean,
    rimColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val style = glass
    val source = remember { MutableInteractionSource() }
    val capShape = RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp)
    val bg = if (full) cs.primary else style.fill
    val fg = if (full) cs.onPrimary else cs.onSurfaceVariant
    Box(
        modifier.clickable(
            interactionSource = source,
            indication = null,
            role = Role.Button,
            onClickLabel = "自定义每日打卡",
            onClick = onClick,
        ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            Modifier
                .padding(bottom = 4.dp)
                .height(22.dp)
                .widthIn(min = 68.dp)
                .pressScale(source, 0.93f)
                .clip(capShape)
                .background(bg)
                .drawWithContent {
                    drawContent()
                    if (!full) {
                        val stroke = 0.75.dp.toPx()
                        val half = stroke / 2f
                        val r = (9.dp.toPx() - half).coerceAtLeast(0f)
                        val path = Path().apply {
                            moveTo(half, size.height)
                            lineTo(half, half + r)
                            arcTo(Rect(half, half, half + 2 * r, half + 2 * r), 180f, 90f, false)
                            lineTo(size.width - half - r, half)
                            arcTo(Rect(size.width - half - 2 * r, half, size.width - half, half + 2 * r), 270f, 90f, false)
                            lineTo(size.width - half, size.height)
                        }
                        drawPath(path, rimColor, style = Stroke(width = stroke))
                    }
                }
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (full) "满格" else "每日",
                fontSize = ringSp(11.5f),
                fontWeight = FontWeight.SemiBold,
                color = fg,
                style = TightLines,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(3.dp))
            Icon(Icons.Rounded.Tune, null, tint = fg, modifier = Modifier.size(11.dp))
        }
    }
}

/**
 * One habit's cell: charged when done, hatched and marked 休 on a rest day ([rest]). A tap checks
 * it; held, its rubric floats beside it ([RubricPeek]) and fades cleanly when the finger lifts.
 */
@Composable
private fun HabitCell(
    h: Habit,
    on: Boolean,
    rest: Boolean,
    labelFontSize: TextUnit,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val haptic = LocalHapticFeedback.current
    var peek by remember { mutableStateOf(false) }
    var mountPeek by remember { mutableStateOf(false) }
    LaunchedEffect(peek) {
        if (peek) mountPeek = true
    }
    val tap by rememberUpdatedState(onClick)
    // The fill moves within the cell so neighbouring labels keep their reading contrast.
    val level by animateFloatAsState(
        if (on) 1f else 0f,
        if (reducedMotion) snap() else tween(if (on) 380 else 200, easing = FastOutSlowInEasing),
        label = "cell",
    )
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(12.dp)
    val emptyFill = if (dark) Color(0x14FFFFFF) else cs.onSurface.copy(alpha = 0.042f)
    val cellBorder = if (on) {
        cs.primary.copy(alpha = if (dark) 0.36f else 0.22f)
    } else {
        cs.outlineVariant.copy(alpha = if (dark) 0.34f else 0.48f)
    }
    val hatch = cs.outline.copy(alpha = 0.16f)
    val chargeStart = cs.primaryContainer
    val chargeEnd = lerp(cs.primaryContainer, cs.primary, if (dark) 0.16f else 0.10f)

    Row(
        modifier
            .pressScale(source, 0.95f)
            .clip(shape)
            .border(0.5.dp, cellBorder, shape)
            .drawBehind {
                drawRect(emptyFill)
                if (rest) {
                    // Thin diagonal strokes: a day off, not an empty cell.
                    val step = 7.dp.toPx()
                    var x = -size.height
                    while (x < size.width) {
                        drawLine(hatch, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 1.dp.toPx())
                        x += step
                    }
                }
                if (level > 0f) {
                    val w = size.width * level
                    drawRect(
                        Brush.horizontalGradient(listOf(chargeStart, chargeEnd), endX = w.coerceAtLeast(1f)),
                        size = Size(w, size.height),
                    )
                }
            }
            .pointerInput(h.key) {
                detectTapGestures(
                    onPress = { at ->
                        val press = PressInteraction.Press(at)
                        source.emit(press)
                        val lifted = tryAwaitRelease()
                        source.emit(if (lifted) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                        peek = false
                    },
                    onLongPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        peek = true
                    },
                    onTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        tap()
                    },
                )
            }
            .semantics(mergeDescendants = true) {
                role = Role.Checkbox
                stateDescription = when {
                    on -> "已完成"
                    rest -> "今天休息"
                    else -> "未完成"
                }
                h.conditions.takeIf { it.isNotEmpty() }?.let { contentDescription = h.label + "，打卡标准：" + it.joinToString("；") }
                onClick { tap(); true }
            }
            .padding(start = 8.dp, end = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = lerp(if (rest) cs.onSurfaceVariant else cs.onSurface, cs.onPrimaryContainer, level)
        Icon(
            h.iconVector,
            null,
            tint = lerp(if (rest) cs.onSurfaceVariant else h.tint, cs.onPrimaryContainer, level),
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(5.dp))
        // Lines as tall as the text, so the name sits in the middle of the cell however short the
        // cell is; Ellipsis avoids slicing half a Chinese character on long custom habit names.
        val tight = LocalTextStyle.current.merge(TightLines)
        Text(
            h.label,
            fontSize = labelFontSize,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = tight,
            modifier = Modifier.weight(1f),
        )
        if (rest) {
            Text(
                "休",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = cs.outline,
                style = tight,
                modifier = Modifier.width(17.dp),
                textAlign = TextAlign.Center,
            )
            return@Row
        }
        val checkShape = RoundedCornerShape(5.5.dp)
        Box(
            Modifier
                .size(17.dp)
                .clip(checkShape)
                .background(if (on) cs.primary else Color.Transparent)
                .border(1.4.dp, if (on) cs.primary else cs.outline.copy(alpha = 0.78f), checkShape),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.animation.AnimatedVisibility(
                on,
                enter = if (reducedMotion) EnterTransition.None else scaleIn(Motion.snappy()) + fadeIn(tween(Motion.SHORT)),
                exit = if (reducedMotion) ExitTransition.None else scaleOut(tween(Motion.SHORT)) + fadeOut(tween(Motion.SHORT)),
            ) {
                Icon(Icons.Rounded.Check, null, tint = cs.onPrimary, modifier = Modifier.size(12.5.dp))
            }
        }
    }
    if (mountPeek) {
        RubricPeek(
            h = h,
            done = on,
            visible = peek,
            onDismissed = { if (!peek) mountPeek = false },
        )
    }
}

/**
 * A habit's rubric, floating to the left of its cell over the ring while the cell is held: a
 * translucent card in the habit's colour that fades and scales out cleanly when the finger lifts.
 */
@Composable
private fun RubricPeek(
    h: Habit,
    done: Boolean,
    visible: Boolean,
    onDismissed: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val latestOnDismissed by rememberUpdatedState(onDismissed)
    val gap = with(LocalDensity.current) { 10.dp.roundToPx() }
    val position = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val left = anchorBounds.left - popupContentSize.width - gap
                val x = if (left >= 0) left else (windowSize.width - popupContentSize.width) / 2
                val y = (anchorBounds.center.y - popupContentSize.height / 2)
                    .coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0))
                return IntOffset(x, y)
            }
        }
    }
    val shown = remember { Animatable(if (reducedMotion && visible) 1f else 0f) }
    LaunchedEffect(visible, reducedMotion) {
        if (visible) {
            if (reducedMotion) shown.snapTo(1f)
            else shown.animateTo(1f, Motion.snappy())
        } else {
            if (reducedMotion) shown.snapTo(0f)
            else shown.animateTo(0f, tween(Motion.SHORT, easing = Motion.Accelerate))
            latestOnDismissed()
        }
    }
    val conditions = h.conditions
    val shape = RoundedCornerShape(20.dp)
    val habitTint = h.tint
    Popup(
        popupPositionProvider = position,
        properties = PopupProperties(focusable = false, clippingEnabled = false),
    ) {
        // Room around the card for its shadow, which the popup's window would otherwise cut.
        Box(Modifier.padding(12.dp)) {
            Column(
                Modifier
                    .widthIn(min = 168.dp, max = 236.dp)
                    .graphicsLayer {
                        val p = shown.value
                        val k = if (reducedMotion) 1f else (0.92f + 0.08f * p)
                        scaleX = k
                        scaleY = k
                        alpha = p.coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin(1f, 0.5f)
                    }
                    .shadow(
                        16.dp,
                        shape,
                        ambientColor = habitTint.copy(alpha = if (dark) 0.45f else 0.30f),
                        spotColor = habitTint.copy(alpha = if (dark) 0.55f else 0.38f),
                    )
                    .clip(shape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                cs.surfaceContainerHigh.copy(alpha = if (dark) 0.96f else 0.97f),
                                cs.surfaceContainer.copy(alpha = if (dark) 0.94f else 0.95f),
                            ),
                        ),
                    )
                    .background(
                        Brush.linearGradient(
                            listOf(habitTint.copy(alpha = if (dark) 0.18f else 0.11f), Color.Transparent),
                        ),
                    )
                    .border(
                        0.75.dp,
                        Brush.linearGradient(
                            listOf(
                                habitTint.copy(alpha = if (dark) 0.52f else 0.38f),
                                Color.White.copy(alpha = if (dark) 0.16f else 0.55f),
                            ),
                        ),
                        shape,
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(habitTint.copy(alpha = if (dark) 0.22f else 0.15f))
                            .border(0.6.dp, habitTint.copy(alpha = if (dark) 0.36f else 0.24f), RoundedCornerShape(9.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(h.iconVector, null, tint = habitTint, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f, fill = false)) {
                        Text(
                            h.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (done) "今天已打卡" else "打卡标准",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (done) habitTint else cs.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (conditions.isEmpty()) {
                    Text(
                        "还没有设打卡标准，点「每日」可以添加",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        conditions.forEach { c ->
                            Row {
                                Box(Modifier.padding(top = 7.dp).size(5.dp).clip(CircleShape).background(habitTint))
                                Spacer(Modifier.width(8.dp))
                                Text(c, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The ring and the habit column side by side on narrow screens, or stacked vertically and scaled up
 * when [stacked] is true (wide two-pane sidebar). When [onOpenLists] is supplied, the lists pocket
 * button sits right below the battery; in the side-by-side layout the right column matches the
 * ring's height (and gently expands when there are many habits so each cell stays comfortably tall).
 */
@Composable
internal fun ViewsAndHabits(
    d: TodoData?,
    today: LocalDate,
    selected: String,
    doneToday: Int,
    totalToday: Int,
    composing: Boolean,
    habits: List<Habit>,
    checked: Set<String>,
    onSelect: (String) -> Unit,
    onHub: () -> Unit,
    onHabit: (Habit) -> Unit,
    onCustomize: () -> Unit,
    modifier: Modifier = Modifier,
    skipped: Set<String> = emptySet(),
    listsCount: Int = 0,
    listAccents: List<Color> = emptyList(),
    activeListAccent: Color? = null,
    onOpenLists: (() -> Unit)? = null,
    stacked: Boolean = false,
) {
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (stacked) {
            val ring = (maxWidth * 0.86f).coerceIn(220.dp, 268.dp)
            val cellH = 42
            val gapH = 5
            val batteryH = (24 + 12 + habits.size * cellH + (habits.size - 1).coerceAtLeast(0) * gapH).dp
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ViewRing(d, today, selected, doneToday, totalToday, composing, onSelect, onHub, ring)
                Spacer(Modifier.height(20.dp))
                HabitBattery(habits, checked, onHabit, onCustomize, Modifier.fillMaxWidth().height(batteryH), skipped)
                if (onOpenLists != null) {
                    Spacer(Modifier.height(14.dp))
                    ListsPocketButton(
                        count = listsCount,
                        accents = listAccents,
                        activeAccent = activeListAccent,
                        onClick = onOpenLists,
                        modifier = Modifier.fillMaxWidth(),
                        height = 50.dp,
                    )
                }
            }
        } else {
            val ring = (maxWidth * 0.58f).coerceAtMost(236.dp)
            val capAndChrome = 22 + 8 + (if (onOpenLists != null) 52 else 0)
            val minCells = habits.size * 26 + (habits.size - 1).coerceAtLeast(0) * 3
            val rightHeight = maxOf(ring, (capAndChrome + minCells).dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ViewRing(d, today, selected, doneToday, totalToday, composing, onSelect, onHub, ring)
                Column(Modifier.weight(1f).height(rightHeight)) {
                    HabitBattery(habits, checked, onHabit, onCustomize, Modifier.weight(1f).fillMaxWidth(), skipped)
                    if (onOpenLists != null) {
                        Spacer(Modifier.height(4.dp))
                        ListsPocketButton(
                            count = listsCount,
                            accents = listAccents,
                            activeAccent = activeListAccent,
                            onClick = onOpenLists,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
