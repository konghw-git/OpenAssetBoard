package com.assetboard.ui.todo

import java.time.ZonedDateTime
import com.assetboard.domain.AppClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.rememberReducedMotion
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import com.assetboard.ui.components.LocalDust
import com.assetboard.ui.theme.NumberStyle
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.assetboard.data.ChecklistItem
import com.assetboard.data.TimeChange
import com.assetboard.data.Todo
import com.assetboard.data.TodoKind
import com.assetboard.domain.todo.DateBadge
import com.assetboard.domain.todo.Recurrence
import com.assetboard.domain.todo.ReminderState
import com.assetboard.domain.todo.TodoStamp
import com.assetboard.domain.todo.TodoStampKind
import com.assetboard.domain.todo.TodoViews
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.SwipeActionsBox
import com.assetboard.ui.components.SwipeGroup
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.verticalScrollWithIndicator
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Today's date, refreshed when the screen resumes and at midnight. */
@Composable
fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(AppClock.today()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                today = AppClock.today()
                val untilMidnight = ChronoUnit.MILLIS.between(java.time.LocalDateTime.now(AppClock.clock), today.plusDays(1).atStartOfDay())
                delay(untilMidnight.coerceAtLeast(1_000) + 500)
            }
        }
    }
    return today
}

/** Refresh date distances on resume and at each minute boundary. */
@Composable
fun rememberDeadlineNow(): ZonedDateTime {
    var now by remember { mutableStateOf(ZonedDateTime.now(AppClock.clock)) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                now = ZonedDateTime.now(AppClock.clock)
                delay((60_000 - Math.floorMod(AppClock.millis(), 60_000L)).coerceAtLeast(1))
            }
        }
    }
    return now
}

/** The quick date choices shared by quick add, the swipe sheet and the detail page. */
enum class QuickDate(val label: String) {
    TODAY("今天"), TOMORROW("明天"), WEEKEND("本周末"), NEXT_MONDAY("下周一");

    fun resolve(today: LocalDate): LocalDate = when (this) {
        TODAY -> today
        TOMORROW -> today.plusDays(1)
        WEEKEND -> if (today.dayOfWeek == DayOfWeek.SATURDAY || today.dayOfWeek == DayOfWeek.SUNDAY) today else today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
        NEXT_MONDAY -> today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
    }
}

/**
 * Quick date presets deduplicated by resolved [LocalDate] (keeping the earliest preset such as
 * 今天/明天 so weekends/Sundays never show two chips pointing to the same date and lighting up together).
 */
internal fun distinctQuickDates(today: LocalDate): List<Pair<QuickDate, LocalDate>> =
    QuickDate.entries.map { it to it.resolve(today) }.distinctBy { it.second }

/** "10月21日 周三", or "明天 · 10月21日 周三" when near. */
fun dayTitle(d: LocalDate, today: LocalDate): String {
    val base = "${d.monthValue}月${d.dayOfMonth}日 ${Recurrence.weekName(d.dayOfWeek)}"
    val year = if (d.year != today.year) "${d.year}年" else ""
    return when (ChronoUnit.DAYS.between(today, d)) {
        0L -> "今天 · $base"
        1L -> "明天 · $base"
        else -> year + base
    }
}

@Composable
fun badgeColor(tone: DateBadge.Tone): Color = when (tone) {
    DateBadge.Tone.ALERT -> MaterialTheme.colorScheme.error
    DateBadge.Tone.WARN -> MaterialTheme.colorScheme.tertiary
    DateBadge.Tone.PLAIN -> MaterialTheme.colorScheme.onSurfaceVariant
}

/**
 * Semantic multi-form check control:
 * 1. Ordinary task — clean squircle box;
 * 2. Important task — warm-red rounded diamond emblem with a micro center dot;
 * 3. Repeating task — symmetric twin-arc cycle ring with tiny directional arrowheads;
 * 4. Timed / strong-reminder task — squircle crowned with delicate twin bell ears;
 * 5. Checklist task — progress squircle tracing checklist completion around its perimeter.
 *
 * Checking smoothly transitions any form into a solid primary squircle with a rounded checkmark
 * and a soft expanding halo.
 */
@Composable
fun CheckCircle(
    checked: Boolean,
    important: Boolean,
    label: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    repeat: Boolean = false,
    enabled: Boolean = true,
    hasReminder: Boolean = false,
    strongRemind: Boolean = false,
    checklistProgress: Float? = null,
) {
    val cs = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotion()
    val scale by animateFloatAsState(
        if (checked) 1f else 0.94f,
        if (reducedMotion) snap() else Motion.snappy(),
        label = "check",
    )
    val fill by animateColorAsState(
        if (checked) cs.primary else Color.Transparent,
        if (reducedMotion) snap() else tween(200),
        label = "fill",
    )
    val uncheckedAlpha by animateFloatAsState(
        if (checked) 0f else 1f,
        if (reducedMotion) snap() else tween(160),
        label = "uncheckedAlpha",
    )
    val shownProgress by animateFloatAsState(
        (checklistProgress ?: 0f).coerceIn(0f, 1f),
        if (reducedMotion) snap() else tween(360),
        label = "checkProgress",
    )
    // The burst runs only on a tick made while on screen, not for a box composed already checked.
    val burst = remember { Animatable(1f) }
    var seen by remember { mutableStateOf(checked) }
    LaunchedEffect(checked, reducedMotion) {
        if (checked && !seen && !reducedMotion) {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(520, easing = Motion.Decelerate))
        } else {
            burst.snapTo(1f)
        }
        seen = checked
    }
    val burstColor = cs.primary
    val squircleShape = CheckSquircleShape
    val perimeterPath = remember { Path() }
    val progressSegment = remember { Path() }
    val pathMeasure = remember { PathMeasure() }
    val arrowPath = remember { Path() }

    Box(
        modifier
            .size(width = TodoCheckWidth, height = 46.dp)
            .clip(CircleShape)
            .semantics { contentDescription = label }
            .toggleable(checked, enabled = enabled, role = Role.Checkbox) { onToggle() }
            .drawBehind {
                val p = burst.value
                if (p <= 0f || p >= 1f) return@drawBehind
                val base = 22.dp.toPx()
                val side = base + (size.minDimension - base) * p
                val topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f)
                val corner = 7.dp.toPx() + 10.dp.toPx() * p
                drawRoundRect(
                    color = burstColor.copy(alpha = 0.48f * (1f - p)),
                    topLeft = topLeft,
                    size = Size(side, side),
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(2.2.dp.toPx() * (1f - p * 0.55f)),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .scale(scale),
            contentAlignment = Alignment.Center,
        ) {
            if (uncheckedAlpha > 0.01f) {
                Canvas(
                    Modifier
                        .size(22.dp)
                        .graphicsLayer { alpha = uncheckedAlpha },
                ) {
                    when {
                        // 2. Important task: warm-red rounded diamond emblem
                        important -> {
                            val strokeW = 1.8.dp.toPx()
                            val side = 15.6.dp.toPx()
                            val corner = 4.5.dp.toPx()
                            val topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f)
                            val rectSize = Size(side, side)
                            rotate(45f) {
                                drawRoundRect(
                                    color = cs.error.copy(alpha = 0.10f),
                                    topLeft = topLeft,
                                    size = rectSize,
                                    cornerRadius = CornerRadius(corner, corner),
                                )
                                drawRoundRect(
                                    color = cs.error,
                                    topLeft = topLeft,
                                    size = rectSize,
                                    cornerRadius = CornerRadius(corner, corner),
                                    style = Stroke(width = strokeW),
                                )
                            }
                            drawCircle(color = cs.error, radius = 1.5.dp.toPx(), center = center)
                        }

                        // 3. Repeating task: symmetric twin-arc cycle ring with directional arrowheads
                        repeat -> {
                            val cycleColor = cs.tertiary
                            val strokeW = 1.8.dp.toPx()
                            val r = 8.2.dp.toPx()
                            val arcTopLeft = Offset(center.x - r, center.y - r)
                            val arcSize = Size(r * 2f, r * 2f)
                            drawArc(
                                color = cycleColor,
                                startAngle = -155f,
                                sweepAngle = 135f,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round),
                            )
                            drawArc(
                                color = cycleColor,
                                startAngle = 25f,
                                sweepAngle = 135f,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round),
                            )
                            val arm = 3.0.dp.toPx()
                            val arrowStroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            for (endDeg in floatArrayOf(-20f, 160f)) {
                                val rad = Math.toRadians(endDeg.toDouble())
                                val tipX = center.x + (r * cos(rad)).toFloat()
                                val tipY = center.y + (r * sin(rad)).toFloat()
                                val a1 = Math.toRadians((endDeg - 54f).toDouble())
                                val a2 = Math.toRadians((endDeg - 130f).toDouble())
                                arrowPath.reset()
                                arrowPath.moveTo(tipX + (arm * cos(a1)).toFloat(), tipY + (arm * sin(a1)).toFloat())
                                arrowPath.lineTo(tipX, tipY)
                                arrowPath.lineTo(tipX + (arm * cos(a2)).toFloat(), tipY + (arm * sin(a2)).toFloat())
                                drawPath(arrowPath, color = cycleColor, style = arrowStroke)
                            }
                        }

                        // 4. Timed / strong-reminder task: squircle with twin bell ears
                        hasReminder -> {
                            val accent = if (strongRemind) cs.error else cs.tertiary
                            val strokeW = 1.75.dp.toPx()
                            val padX = 2.4.dp.toPx()
                            val top = 3.4.dp.toPx()
                            val boxW = size.width - padX * 2f
                            val boxH = size.height - 4.8.dp.toPx()
                            val corner = 5.4.dp.toPx()
                            drawRoundRect(
                                color = accent.copy(alpha = 0.10f),
                                topLeft = Offset(padX, top),
                                size = Size(boxW, boxH),
                                cornerRadius = CornerRadius(corner, corner),
                            )
                            drawRoundRect(
                                color = accent,
                                topLeft = Offset(padX, top),
                                size = Size(boxW, boxH),
                                cornerRadius = CornerRadius(corner, corner),
                                style = Stroke(width = strokeW),
                            )
                            val earSize = Size(6.4.dp.toPx(), 6.4.dp.toPx())
                            val earStroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                            drawArc(
                                color = accent,
                                startAngle = 196f,
                                sweepAngle = 66f,
                                useCenter = false,
                                topLeft = Offset(1.0.dp.toPx(), 0.9.dp.toPx()),
                                size = earSize,
                                style = earStroke,
                            )
                            drawArc(
                                color = accent,
                                startAngle = 278f,
                                sweepAngle = 66f,
                                useCenter = false,
                                topLeft = Offset(size.width - 7.4.dp.toPx(), 0.9.dp.toPx()),
                                size = earSize,
                                style = earStroke,
                            )
                        }

                        // 5. Checklist composite task: progress squircle
                        checklistProgress != null -> {
                            val strokeW = 1.8.dp.toPx()
                            val inset = strokeW / 2f
                            val left = inset
                            val top = inset
                            val right = size.width - inset
                            val bottom = size.height - inset
                            val r = 6.2.dp.toPx()
                            val hasProg = shownProgress > 0.001f
                            drawRoundRect(
                                color = if (hasProg) cs.primary.copy(alpha = 0.06f) else cs.surfaceContainerHighest.copy(alpha = 0.35f),
                                topLeft = Offset(left, top),
                                size = Size(right - left, bottom - top),
                                cornerRadius = CornerRadius(r, r),
                            )
                            drawRoundRect(
                                color = if (hasProg) cs.outline.copy(alpha = 0.42f) else cs.outline,
                                topLeft = Offset(left, top),
                                size = Size(right - left, bottom - top),
                                cornerRadius = CornerRadius(r, r),
                                style = Stroke(width = strokeW),
                            )
                            if (!hasProg) {
                                val lineW = 1.4.dp.toPx()
                                val dy = 2.2.dp.toPx()
                                drawLine(
                                    color = cs.outline.copy(alpha = 0.65f),
                                    start = Offset(center.x - 4.0.dp.toPx(), center.y - dy),
                                    end = Offset(center.x + 4.0.dp.toPx(), center.y - dy),
                                    strokeWidth = lineW,
                                    cap = StrokeCap.Round,
                                )
                                drawLine(
                                    color = cs.outline.copy(alpha = 0.48f),
                                    start = Offset(center.x - 4.0.dp.toPx(), center.y + dy),
                                    end = Offset(center.x + 1.8.dp.toPx(), center.y + dy),
                                    strokeWidth = lineW,
                                    cap = StrokeCap.Round,
                                )
                            } else {
                                val cx = center.x
                                perimeterPath.reset()
                                perimeterPath.moveTo(cx, top)
                                perimeterPath.lineTo(right - r, top)
                                perimeterPath.arcTo(Rect(right - 2f * r, top, right, top + 2f * r), -90f, 90f, false)
                                perimeterPath.lineTo(right, bottom - r)
                                perimeterPath.arcTo(Rect(right - 2f * r, bottom - 2f * r, right, bottom), 0f, 90f, false)
                                perimeterPath.lineTo(left + r, bottom)
                                perimeterPath.arcTo(Rect(left, bottom - 2f * r, left + 2f * r, bottom), 90f, 90f, false)
                                perimeterPath.lineTo(left, top + r)
                                perimeterPath.arcTo(Rect(left, top, left + 2f * r, top + 2f * r), 180f, 90f, false)
                                perimeterPath.lineTo(cx, top)
                                pathMeasure.setPath(perimeterPath, false)
                                progressSegment.reset()
                                pathMeasure.getSegment(0f, pathMeasure.length * shownProgress, progressSegment, true)
                                drawPath(
                                    path = progressSegment,
                                    color = cs.primary,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                )
                            }
                        }

                        // 1. Ordinary single task: crisp squircle box
                        else -> {
                            val strokeW = 1.8.dp.toPx()
                            val inset = strokeW / 2f
                            val corner = 6.2.dp.toPx()
                            drawRoundRect(
                                color = cs.surfaceContainerHighest.copy(alpha = 0.35f),
                                topLeft = Offset(inset, inset),
                                size = Size(size.width - strokeW, size.height - strokeW),
                                cornerRadius = CornerRadius(corner, corner),
                            )
                            drawRoundRect(
                                color = cs.outline,
                                topLeft = Offset(inset, inset),
                                size = Size(size.width - strokeW, size.height - strokeW),
                                cornerRadius = CornerRadius(corner, corner),
                                style = Stroke(width = strokeW),
                            )
                        }
                    }
                }
            }
            Box(
                Modifier
                    .size(22.dp)
                    .clip(squircleShape)
                    .background(fill),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedVisibility(
                    checked,
                    enter = if (reducedMotion) EnterTransition.None else scaleIn(Motion.snappy()) + fadeIn(tween(Motion.SHORT)),
                    exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(Motion.SHORT)),
                ) {
                    Icon(Icons.Rounded.Check, null, tint = cs.onPrimary, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

internal val CheckSquircleShape = RoundedCornerShape(7.dp)
internal val CheckNodeShape = RoundedCornerShape(4.5.dp)

data class RowExtras(
    val listName: String? = null,
    val listColor: Color? = null,
    val checklistDone: Int = 0,
    val checklistTotal: Int = 0,
)

val TodoCardShape = RoundedCornerShape(18.dp)

/**
 * A todo's title wherever it is a row: on the card, being edited in place, a list's name. One
 * style, so text never shifts between showing and editing.
 */
val todoTitleStyle: TextStyle
    @Composable @ReadOnlyComposable get() = MaterialTheme.typography.bodyLarge.copy(
        fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.15.sp,
    )

/** A checklist item's text, under its todo and while being edited there. */
val checkItemStyle: TextStyle
    @Composable @ReadOnlyComposable get() = MaterialTheme.typography.bodyMedium.copy(
        fontSize = 14.5.sp, lineHeight = 20.sp, letterSpacing = 0.15.sp,
    )

/** One todo as a card: semantic check control, title, right-aligned trailing anchor and overflow meta. */
@Composable
fun TodoRow(
    todo: Todo,
    done: Boolean,
    today: LocalDate,
    extras: RowExtras,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    inUpcoming: Boolean = false,
    /** Shown under the title as small check points while the todo is open; empty hides them. */
    checklist: List<ChecklistItem> = emptyList(),
    /** Null makes the check points read-only (selecting, sorting). */
    onToggleItem: ((String) -> Unit)? = null,
    /** A check point swiped left turns to dust on its own and goes; null keeps them in place. */
    onDeleteItem: ((String) -> Unit)? = null,
    /** A tap on a check point's text edits it in place, as a tap on the title does; null makes the tap tick it. */
    onEditItem: ((String) -> Unit)? = null,
    swipe: SwipeGroup? = null,
    /** Picked up and being dragged. */
    lifted: Boolean = false,
    shape: Shape = TodoCardShape,
    /** Dedicated top-right drag handle for reordering this todo; placed to the right of progress/meta pills. */
    reorderHandle: (@Composable () -> Unit)? = null,
    /** Whether to display user-facing edit/completion timestamps on the row (hidden in logbook where the list pill already shows it). */
    showTimestamp: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val checklistDrag = LocalChecklistDrag.current
    val todoMergeDrag = LocalTodoMergeDrag.current
    val mergeTarget = todoMergeDrag?.isTarget(todo.id) == true
    val mergeHeld = todoMergeDrag?.isHeldStatic(todo.id) == true
    val mergeDimmed = todoMergeDrag?.isSourceDimmed(todo.id) == true
    val highlighted = selected || mergeTarget || (checklistDrag?.item != null && checklistDrag.drop?.todoId == todo.id && checklistDrag.item?.todoId != todo.id)
    val badge = if (todo.deadline != null) TodoViews.trailing(todo, today, inUpcoming, rememberDeadlineNow())
        else if (done) null else TodoViews.trailing(todo, today, inUpcoming)
    // While a checklist item is dragged, the lists show where it would land.
    val points = if (done) emptyList() else checklistDrag.preview(todo.id, checklist)
    val tint by animateColorAsState(
        when {
            highlighted -> cs.primary.copy(alpha = 0.16f)
            todo.important && !done -> cs.error.copy(alpha = 0.035f)
            else -> Color.Transparent
        },
        tween(200),
        label = "tint",
    )
    val lift by animateFloatAsState(if (lifted || mergeHeld) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "lift")
    val cardAlpha by animateFloatAsState(if (mergeDimmed) 0.36f else 1f, tween(160), label = "mergeDim")
    var headerHeight by remember { mutableIntStateOf(0) }
    val checklistProgress = if (extras.checklistTotal > 0) extras.checklistDone.toFloat() / extras.checklistTotal else null
    val hasReminder = !done && todo.remindTime != null
    val ahead = if (hasReminder) ReminderState.advanceShort(todo.remindBefore) else null
    val todoStamp = if (showTimestamp) TodoViews.todoDisplayStamp(todo, done) else null
    val todoStampText = todoStamp?.let { TodoViews.stampLabel(it.at, today) }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .checklistTarget(todo.id)
            .todoMergeTarget(todo.id)
            .graphicsLayer {
                scaleX = 1f + 0.03f * lift
                scaleY = scaleX
                alpha = cardAlpha
            }
            .glass(shape, glass, tint, elevation = 21.dp * lift)
            .clip(shape)
            .then(
                when {
                    highlighted -> Modifier.border(1.5.dp, cs.primary, shape)
                    todo.important && !done -> Modifier.border(0.9.dp, cs.error.copy(alpha = 0.22f), shape)
                    else -> Modifier
                },
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .heightIn(min = 50.dp),
    ) {
        val density = LocalDensity.current
        val hasReorderHandle = reorderHandle != null
        val useTrailingMeta = maxWidth >= 316.dp && density.fontScale < 1.3f && trailing == null
        val maxTrailingPills = when {
            !useTrailingMeta -> 0
            hasReorderHandle && (todo.title.length > 10 || maxWidth < 368.dp) -> 1
            todo.title.length > 14 -> 1
            maxWidth < 344.dp && todo.title.length > 8 -> 1
            else -> 2
        }

        val hasChecklist = extras.checklistTotal > 0
        val hasList = !extras.listName.isNullOrBlank()
        val hasShortBadge = badge != null && !badge.deadline
        val reminderFitsTrailing = hasReminder && ahead == null

        var trailingSlots = 0
        val showChecklistInTrailing = hasChecklist
        if (showChecklistInTrailing) trailingSlots++

        val showReminderInTrailing = useTrailingMeta && reminderFitsTrailing && trailingSlots < maxTrailingPills
        if (showReminderInTrailing) trailingSlots++

        val showListInTrailing = useTrailingMeta && hasList && trailingSlots < maxTrailingPills
        if (showListInTrailing) trailingSlots++

        val showShortBadgeInTrailing = useTrailingMeta && hasShortBadge && trailingSlots < maxTrailingPills
        if (showShortBadgeInTrailing) trailingSlots++

        val showImportantInTrailing = useTrailingMeta && todo.important && !done && trailingSlots == 0
        if (showImportantInTrailing) trailingSlots++

        val showCompletedStampInTrailing = done && todoStamp != null && todoStampText != null &&
            useTrailingMeta && trailingSlots < maxTrailingPills
        if (showCompletedStampInTrailing) trailingSlots++

        val showBadgeInBottom = badge != null && !showShortBadgeInTrailing
        val showReminderInBottom = hasReminder && !showReminderInTrailing
        val showListInBottom = hasList && !showListInTrailing
        val showNotesInBottom = todo.notes.isNotBlank()
        val showStampInBottom = todoStamp != null && todoStampText != null && !showCompletedStampInTrailing
        val showRepeatStandalone = todo.kind == TodoKind.REPEAT_SOURCE && (done || todo.important || !useTrailingMeta)
        val hasBottomMeta = showBadgeInBottom || showReminderInBottom || showListInBottom || showNotesInBottom || showStampInBottom || showRepeatStandalone
        val showRepeatInBottom = todo.kind == TodoKind.REPEAT_SOURCE && hasBottomMeta
        val showFallbackTrailing = useTrailingMeta && trailingSlots == 0 && !hasBottomMeta && (!hasReorderHandle || done)
        val hasTrailingAnchor = trailingSlots > 0 || showFallbackTrailing || hasReorderHandle

        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = if (hasReorderHandle) 10.dp else 12.dp, top = 4.dp, bottom = if (points.isEmpty()) 4.dp else 8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().then(headerModifier).heightIn(min = 46.dp).onSizeChanged { headerHeight = it.height },
                // With check points under the title, the box and badge stay with the title line.
                verticalAlignment = if (points.isEmpty()) Alignment.CenterVertically else Alignment.Top,
            ) {
                CheckCircle(
                    checked = done,
                    important = todo.important,
                    label = todo.title,
                    onToggle = onToggle,
                    repeat = todo.kind == TodoKind.REPEAT_SOURCE,
                    hasReminder = hasReminder,
                    strongRemind = todo.strongRemind,
                    checklistProgress = checklistProgress,
                )
                // With check points, the title line is centred on the check box; otherwise the row centres it.
                Column(
                    Modifier
                        .weight(1f)
                        .padding(
                            top = when {
                                points.isEmpty() -> 6.dp
                                hasReorderHandle -> 8.dp
                                else -> 12.dp
                            },
                            bottom = 6.dp,
                        ),
                ) {
                    Row(
                        Modifier.fillMaxWidth().then(if (hasReorderHandle) Modifier.heightIn(min = 32.dp) else Modifier),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            todo.title,
                            style = todoTitleStyle,
                            color = if (done) cs.onSurfaceVariant else cs.onSurface,
                            textDecoration = if (done) TextDecoration.LineThrough else null,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (hasTrailingAnchor) {
                            Spacer(Modifier.width(if (hasReorderHandle) 6.dp else 8.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (showShortBadgeInTrailing) TrailingDatePill(badge!!)
                                if (showImportantInTrailing) TrailingImportantPill()
                                if (showListInTrailing) {
                                    ListTagPill(
                                        name = extras.listName!!,
                                        listColor = extras.listColor,
                                        maxWidth = if (trailingSlots > 1) 92.dp else 108.dp,
                                    )
                                }
                                if (showReminderInTrailing) TrailingReminderPill(todo.remindTime!!, todo.strongRemind)
                                if (showChecklistInTrailing) ChecklistProgress(extras.checklistDone, extras.checklistTotal)
                                if (showCompletedStampInTrailing) TrailingCompletedStampPill(todoStampText!!)
                                if (showFallbackTrailing) {
                                    if (done) {
                                        TrailingCompletedStampPill(todoStampText ?: "已完成", rawLabel = todoStampText == null)
                                    } else {
                                        Icon(
                                            Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = cs.outline.copy(alpha = 0.34f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                reorderHandle?.invoke()
                            }
                        }
                    }
                    if (hasBottomMeta) {
                        val showFullWidthDeadline = showBadgeInBottom && badge!!.deadline && useTrailingMeta
                        if (showFullWidthDeadline) {
                            DateChip(badge!!, singleLineFullWidth = true, modifier = Modifier.padding(top = 5.dp))
                        }
                        val showInlineBadgeInFlow = showBadgeInBottom && !showFullWidthDeadline
                        val hasSecondaryBottomMeta = showInlineBadgeInFlow || showReminderInBottom || showRepeatInBottom || showNotesInBottom || showStampInBottom || showListInBottom
                        if (hasSecondaryBottomMeta) {
                            // Remaining metadata not consumed by the trailing anchor: full width below the title.
                            if (useTrailingMeta && showListInBottom) {
                                val hasLeftSecondaryMeta = showInlineBadgeInFlow || showReminderInBottom || showRepeatInBottom || showNotesInBottom || showStampInBottom
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (hasLeftSecondaryMeta) {
                                        FlowRow(
                                            Modifier.weight(1f),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            itemVerticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            if (showInlineBadgeInFlow) DateChip(badge!!)
                                            if (showReminderInBottom) {
                                                MetaChip(
                                                    if (todo.strongRemind) Icons.Outlined.Alarm else Icons.Outlined.Notifications,
                                                    if (ahead == null) todo.remindTime!! else "${todo.remindTime} · $ahead",
                                                    if (todo.strongRemind) cs.error else cs.onSurfaceVariant,
                                                )
                                            }
                                            if (showRepeatInBottom) Icon(Icons.Outlined.Repeat, "重复待办", tint = cs.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                            if (showNotesInBottom) MetaChip(Icons.Outlined.StickyNote2, "有备注", cs.onSurfaceVariant)
                                            if (showStampInBottom) TodoStampMetaChip(todoStamp!!, todoStampText!!)
                                        }
                                        Spacer(Modifier.width(8.dp))
                                    } else {
                                        Spacer(Modifier.weight(1f))
                                    }
                                    ListTagPill(
                                        name = extras.listName!!,
                                        listColor = extras.listColor,
                                        maxWidth = 136.dp,
                                    )
                                }
                            } else {
                                FlowRow(
                                    Modifier.padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    itemVerticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (showInlineBadgeInFlow) DateChip(badge!!)
                                    if (showReminderInBottom) {
                                        MetaChip(
                                            if (todo.strongRemind) Icons.Outlined.Alarm else Icons.Outlined.Notifications,
                                            if (ahead == null) todo.remindTime!! else "${todo.remindTime} · $ahead",
                                            if (todo.strongRemind) cs.error else cs.onSurfaceVariant,
                                        )
                                    }
                                    if (showRepeatInBottom) Icon(Icons.Outlined.Repeat, "重复待办", tint = cs.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                    if (showNotesInBottom) MetaChip(Icons.Outlined.StickyNote2, "有备注", cs.onSurfaceVariant)
                                    if (showStampInBottom) TodoStampMetaChip(todoStamp!!, todoStampText!!)
                                    if (showListInBottom) {
                                        ListTagPill(
                                            name = extras.listName!!,
                                            listColor = extras.listColor,
                                            maxWidth = 136.dp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                trailing?.invoke()
            }
            if (points.isNotEmpty()) {
                val lead = with(density) { headerHeight.toDp() } - CircleBottom - LineGap
                InlineChecklist(points, today, onToggleItem, onDeleteItem, onEditItem, swipe, lead.coerceAtLeast(0.dp))
            }
        }
    }
}

/** Right-aligned completed-at capsule for a ticked todo row. */
@Composable
private fun TrailingCompletedStampPill(label: String, rawLabel: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(cs.primary.copy(alpha = 0.11f))
            .padding(horizontal = 7.dp, vertical = 2.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!rawLabel) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.primary, modifier = Modifier.size(11.dp))
            Spacer(Modifier.width(3.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp).merge(NumberStyle),
            color = cs.primary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Quiet bottom-row timestamp chip clearly distinguished from reminder times by icon and prefix. */
@Composable
private fun TodoStampMetaChip(stamp: TodoStamp, label: String) {
    val cs = MaterialTheme.colorScheme
    val (icon, text, color) = when (stamp.kind) {
        TodoStampKind.COMPLETED -> Triple(Icons.Rounded.Check, "完成于 $label", cs.primary)
        TodoStampKind.EDITED -> Triple(Icons.Outlined.Edit, "编辑 $label", cs.onSurfaceVariant.copy(alpha = 0.78f))
        TodoStampKind.CREATED -> Triple(Icons.Outlined.Schedule, "建于 $label", cs.onSurfaceVariant.copy(alpha = 0.72f))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(11.5.dp))
        Spacer(Modifier.width(3.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp).merge(NumberStyle),
            color = color,
            fontWeight = if (stamp.kind == TodoStampKind.COMPLETED) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Right-aligned reminder time capsule in the trailing anchor. */
@Composable
private fun TrailingReminderPill(time: String, strong: Boolean) {
    val cs = MaterialTheme.colorScheme
    val bg = if (strong) cs.error.copy(alpha = 0.11f) else cs.primary.copy(alpha = 0.09f)
    val fg = if (strong) cs.error else cs.primary
    Row(
        Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (strong) Icons.Outlined.Alarm else Icons.Outlined.Notifications,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            time,
            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
            color = fg,
            fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/**
 * Unified list/logbook ownership capsule shared between the title-line trailing anchor and
 * the right-aligned slot of the secondary bottom row, pairing a custom micro folder-ear emblem
 * (visually echoing `ListsFolderBadge`) with the list name.
 */
@Composable
internal fun ListTagPill(name: String, listColor: Color?, maxWidth: Dp) {
    val cs = MaterialTheme.colorScheme
    val accent = listColor ?: cs.outline
    Row(
        Modifier
            .widthIn(max = maxWidth)
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.11f))
            .padding(horizontal = 7.dp, vertical = 2.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(width = 11.dp, height = 10.dp)) {
            val w = size.width
            val h = size.height
            val cr = 1.4.dp.toPx().coerceAtMost(minOf(w, h) * 0.24f)
            val l = w * 0.04f
            val r = w * 0.96f
            val tabT = h * 0.08f
            val bodyT = h * 0.30f
            val b = h * 0.92f
            val tabEnd = w * 0.43f
            val stepX = w * 0.56f

            val folder = Path().apply {
                moveTo(l, tabT + cr)
                quadraticTo(l, tabT, l + cr, tabT)
                lineTo(tabEnd - cr * 0.35f, tabT)
                quadraticTo(tabEnd + cr * 0.35f, tabT, stepX, bodyT)
                lineTo(r - cr, bodyT)
                quadraticTo(r, bodyT, r, bodyT + cr)
                lineTo(r, b - cr)
                quadraticTo(r, b, r - cr, b)
                lineTo(l + cr, b)
                quadraticTo(l, b, l, b - cr)
                close()
            }
            drawPath(path = folder, color = accent.copy(alpha = 0.88f))
            val ridgeY = bodyT + (b - bodyT) * 0.22f
            drawLine(
                color = cs.surface.copy(alpha = 0.40f),
                start = Offset(l + cr * 1.05f, ridgeY),
                end = Offset(r - cr * 1.05f, ridgeY),
                strokeWidth = 0.85.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            name,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Right-aligned short non-deadline date / overdue capsule in the trailing anchor. */
@Composable
private fun TrailingDatePill(badge: DateBadge) {
    val fg = badgeColor(badge.tone)
    Row(
        Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(fg.copy(alpha = 0.11f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = fg, modifier = Modifier.size(11.dp))
        Spacer(Modifier.width(3.dp))
        Text(
            badge.text,
            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
            color = fg,
            fontWeight = if (badge.tone == DateBadge.Tone.ALERT || badge.tone == DateBadge.Tone.WARN) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** Right-aligned warm priority badge for important tasks with no other trailing pill. */
@Composable
private fun TrailingImportantPill() {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(cs.error.copy(alpha = 0.11f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(5.5.dp)
                .graphicsLayer { rotationZ = 45f }
                .clip(RoundedCornerShape(1.5.dp))
                .background(cs.error),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            "重要",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = cs.error,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/** Dedicated top-right grip pill for press-and-drag reordering of a todo card. */
@Composable
internal fun TodoDragHandle(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (active) cs.primary.copy(alpha = 0.16f) else cs.surfaceContainerHighest.copy(alpha = 0.62f),
        tween(160),
        label = "dragHandleBg",
    )
    val tint by animateColorAsState(
        if (active) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.65f),
        tween(160),
        label = "dragHandleTint",
    )
    Box(
        Modifier
            .layout { measurable, _ ->
                val touchW = 46.dp.roundToPx()
                val touchH = 48.dp.roundToPx()
                val layoutW = 32.dp.roundToPx()
                val layoutH = 30.dp.roundToPx()
                val p = measurable.measure(Constraints.fixed(touchW, touchH))
                layout(layoutW, layoutH) {
                    p.placeRelative((layoutW - touchW) / 2, (layoutH - touchH) / 2)
                }
            }
            .heightIn(min = 48.dp)
            .widthIn(min = 46.dp)
            .then(modifier)
            .semantics { contentDescription = "拖动排序：$label" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 32.dp, height = 30.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(bg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.DragHandle,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

/** Right-aligned progress capsule: a mini ring filling as the checklist gets done, with tabular "done/total". */
@Composable
private fun ChecklistProgress(done: Int, total: Int) {
    val cs = MaterialTheme.colorScheme
    val all = done == total
    val shown by animateFloatAsState(done.toFloat() / total, tween(400), label = "checklist")
    val bg = if (all) cs.primaryContainer.copy(alpha = 0.75f) else cs.surfaceContainerHighest.copy(alpha = 0.72f)
    val textColor = if (all) cs.onPrimaryContainer else cs.onSurfaceVariant
    val track = cs.onSurface.copy(alpha = 0.18f)
    val fill = cs.primary
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(13.dp).drawBehind {
                val w = 1.9.dp.toPx()
                val arc = Size(size.width - w, size.height - w)
                drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), arc, style = Stroke(w))
                if (shown > 0f) drawArc(fill, -90f, 360f * shown, false, Offset(w / 2, w / 2), arc, style = Stroke(w, cap = StrokeCap.Round))
            },
        )
        Spacer(Modifier.width(4.dp))
        Text(
            "$done/$total",
            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
            color = textColor,
            fontWeight = if (all) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** The check rail stays aligned between display and inline editing. */
internal val TodoCheckWidth = 44.dp
/** Where the card's check circle ends, from the top of the title line (46dp box height / 2 + 11dp radius). */
private val CircleBottom = 34.dp
/** The air between a circle or node and the line running into it. */
private val LineGap = 3.dp
/** The width of the column the line runs down: the check circle's, so they share a centre. */
private val RailWidth = TodoCheckWidth
private val NodeSize = 14.dp
private val CheckPointTopPad = 9.dp

/**
 * The todo's checklist under it, as a thread from the card's check circle: each item is a node
 * aligned with its first text line on a rail running down from the circle, its text flush with
 * the todo title, and its tick/edit timestamp aligned cleanly along the right edge.
 */
@Composable
private fun InlineChecklist(
    items: List<ChecklistItem>,
    today: LocalDate,
    onToggle: ((String) -> Unit)?,
    onDelete: ((String) -> Unit)?,
    onEdit: ((String) -> Unit)?,
    swipe: SwipeGroup?,
    lead: Dp,
    modifier: Modifier = Modifier,
) {
    val onTap = onEdit ?: onToggle
    Column(modifier.padding(top = ChecklistGap).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ChecklistGap)) {
        items.forEachIndexed { i, item ->
            key(item.id) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).checklistRow(item, handle = false).slideToPlace()) {
                    CheckNode(item, above = if (i == 0) lead + ChecklistGap else ChecklistGap, last = i == items.lastIndex, onToggle)
                    Box(Modifier.weight(1f)) {
                        if (onDelete == null) {
                            Box(Modifier.fillMaxWidth().checklistHandle(item.id)) {
                                CheckPoint(item, today, onTap)
                            }
                        } else {
                            SwipeActionsBox(checklistKey(item.id), swipe, CheckPointShape, onDelete = { onDelete(item.id) }, compact = true) {
                                Box(Modifier.fillMaxWidth().checklistHandle(item.id)) {
                                    CheckPoint(item, today, onTap)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val ChecklistGap = 0.dp

/** The dust and swipe key of a checklist item, in the list and in the detail. */
internal fun checklistKey(id: String) = "check:$id"

private val CheckPointShape = RoundedCornerShape(10.dp)

/**
 * An item's place on the thread: the node stays optically aligned with the first line of the item
 * text (centered naturally on single-line rows, anchored cleanly at the top line on multi-line
 * items), with the thread running down from [above] and continuing below unless [last].
 */
@Composable
private fun CheckNode(item: ChecklistItem, above: Dp, last: Boolean, onToggle: ((String) -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotion()
    val dust = LocalDust.current
    val density = LocalDensity.current
    val hidden = dust?.isHidden(checklistKey(item.id)) == true
    val scale by animateFloatAsState(
        if (item.done) 1f else 0.86f,
        if (reducedMotion) snap() else Motion.snappy(),
        label = "node",
    )
    val fill by animateColorAsState(
        if (item.done) cs.primary else cs.surfaceContainerHighest.copy(alpha = 0.35f),
        if (reducedMotion) snap() else tween(200),
        label = "nodeFill",
    )
    val into by animateColorAsState(
        if (item.done) cs.primary.copy(alpha = 0.55f) else cs.outline.copy(alpha = 0.42f),
        if (reducedMotion) snap() else tween(260),
        label = "thread",
    )
    val rest = cs.outline.copy(alpha = 0.42f)
    val source = remember { MutableInteractionSource() }
    val nodeMidY = CheckPointTopPad + (10f * density.fontScale).dp
    Box(
        Modifier
            .width(RailWidth)
            .fillMaxHeight()
            .graphicsLayer { alpha = if (hidden) 0f else 1f }
            .drawBehind {
                val x = size.width / 2f
                val mid = nodeMidY.toPx().coerceIn(NodeSize.toPx() / 2f, (size.height - NodeSize.toPx() / 2f).coerceAtLeast(NodeSize.toPx() / 2f))
                val r = NodeSize.toPx() / 2f
                val gap = LineGap.toPx()
                val w = 1.5.dp.toPx()
                val topEnd = mid - r - gap
                if (topEnd > -above.toPx()) {
                    drawLine(into, Offset(x, -above.toPx()), Offset(x, topEnd), strokeWidth = w, cap = StrokeCap.Round)
                }
                if (!last) {
                    val botStart = mid + r + gap
                    if (botStart < size.height) {
                        drawLine(rest, Offset(x, botStart), Offset(x, size.height), strokeWidth = w, cap = StrokeCap.Round)
                    }
                }
            }
            .then(if (onToggle != null) Modifier.semantics { contentDescription = item.text }
                .toggleable(item.done, source, androidx.compose.foundation.LocalIndication.current, role = Role.Checkbox) { onToggle(item.id) } else Modifier),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            Modifier
                .padding(top = (nodeMidY - NodeSize / 2).coerceAtLeast(0.dp))
                .size(NodeSize)
                .scale(scale)
                .clip(CheckNodeShape)
                .background(fill)
                .border(if (item.done) 0.dp else 1.4.dp, cs.outline, CheckNodeShape),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                item.done,
                enter = if (reducedMotion) EnterTransition.None else scaleIn(Motion.snappy()) + fadeIn(tween(Motion.SHORT)),
                exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(Motion.SHORT)),
            ) {
                Icon(Icons.Rounded.Check, null, tint = cs.onPrimary, modifier = Modifier.size(10.dp))
            }
        }
    }
}

/**
 * An item's text beside its node, flush with the todo title above, with its tick or edit timestamp
 * aligned along the right edge (or tucked cleanly underneath on long cross-day stamps / large fonts).
 */
@Composable
private fun CheckPoint(item: ChecklistItem, today: LocalDate, onTap: ((String) -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    val fontScale = LocalDensity.current.fontScale
    val text by animateColorAsState(if (item.done) cs.onSurfaceVariant else cs.onSurface, tween(200), label = "pointText")
    val stamp = TodoViews.checklistDisplayStamp(item)
    val stampText = stamp?.let { TodoViews.stampLabel(it.at, today) }
    val placeInline = stamp != null && stampText != null && fontScale < 1.3f && (stampText.length <= 5 || item.text.length <= 14)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(CheckPointShape)
            .then(if (onTap != null) Modifier.clickable { onTap(item.id) } else Modifier)
            .heightIn(min = 38.dp)
            .padding(start = 0.dp, end = 2.dp, top = CheckPointTopPad, bottom = CheckPointTopPad),
        verticalArrangement = Arrangement.Center,
    ) {
        if (placeInline) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Text(
                    item.text,
                    style = checkItemStyle,
                    color = text,
                    textDecoration = if (item.done) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                ChecklistStampBadge(
                    stamp!!,
                    stampText!!,
                    inline = true,
                    modifier = Modifier.padding(top = if (stamp.kind == TodoStampKind.COMPLETED) 1.5.dp else 2.5.dp),
                )
            }
        } else {
            Text(
                item.text,
                style = checkItemStyle,
                color = text,
                textDecoration = if (item.done) TextDecoration.LineThrough else null,
            )
            if (stamp != null && stampText != null) {
                ChecklistStampBadge(stamp, stampText, inline = false, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

@Composable
internal fun ChecklistStampBadge(stamp: TodoStamp, label: String, inline: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    if (stamp.kind == TodoStampKind.COMPLETED) {
        val text = if (inline) label else "完成于 $label"
        Row(
            modifier
                .clip(RoundedCornerShape(6.dp))
                .background(cs.primary.copy(alpha = 0.09f))
                .padding(horizontal = 5.dp, vertical = 1.5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.primary, modifier = Modifier.size(10.dp))
            Spacer(Modifier.width(2.5.dp))
            Text(
                text,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 14.sp).merge(NumberStyle),
                color = cs.primary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
    } else {
        val text = when {
            inline -> label
            stamp.kind == TodoStampKind.EDITED -> "编辑于 $label"
            else -> "创建于 $label"
        }
        val color = cs.onSurfaceVariant.copy(alpha = 0.68f)
        Row(modifier.padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!inline) {
                Icon(
                    if (stamp.kind == TodoStampKind.EDITED) Icons.Outlined.Edit else Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(11.dp),
                )
                Spacer(Modifier.width(3.dp))
            }
            Text(
                text,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 14.sp).merge(NumberStyle),
                color = color,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** A tinted icon with optional text: reminder time, repeat, a date. */
@Composable
internal fun MetaChip(icon: ImageVector, text: String, color: Color, bold: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(3.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, fontWeight = if (bold) FontWeight.SemiBold else null)
    }
}

/** A date tag on the line of tags: a deadline's with the event icon, a plan date's with the calendar. */
@Composable
internal fun DateChip(badge: DateBadge, singleLineFullWidth: Boolean = false, modifier: Modifier = Modifier) {
    if (!badge.deadline) {
        MetaChip(Icons.Outlined.CalendarToday, badge.text, badgeColor(badge.tone), bold = badge.tone == DateBadge.Tone.ALERT)
        return
    }
    val color = badgeColor(badge.tone)
    if (singleLineFullWidth) {
        Row(
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(color.copy(alpha = 0.10f))
                .padding(horizontal = 9.dp, vertical = 4.5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Event, null, tint = color, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                badge.text,
                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                color = color,
                fontWeight = if (badge.tone == DateBadge.Tone.ALERT) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    Row(
        modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.11f)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Event, null, tint = color, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(3.dp))
        Text(
            badge.text.replace(" · ", "\n"),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = if (badge.tone == DateBadge.Tone.ALERT) FontWeight.SemiBold else null,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickDialog(
    initial: LocalTime?,
    onDismiss: () -> Unit,
    onPick: (LocalTime) -> Unit,
    onClear: (() -> Unit)? = null,
    title: String = "提醒时刻",
    clearLabel: String = "不提醒",
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var seed by remember { mutableStateOf(initial ?: LocalTime.of(9, 0)) }
    var presetKey by remember { mutableIntStateOf(0) }
    val state = key(presetKey) { rememberTimePickerState(seed.hour, seed.minute, is24Hour = true) }
    val selectedTime = LocalTime.of(state.hour, state.minute)

    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        val pillShape = RoundedCornerShape(50)

        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = title,
                subtitle = "当前已选 ${timeLabel(selectedTime)} · 到点准时提醒",
                icon = Icons.Outlined.Schedule,
                accent = cs.primary,
                closeDescription = "关闭",
                onClose = dismiss,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                QuickTimes.forEach { qt ->
                    SelectionPill(
                        label = timeLabel(qt),
                        selected = selectedTime == qt,
                        tabular = true,
                        onClick = {
                            seed = qt
                            presetKey++
                        },
                    )
                }
            }

            SheetGroupCard(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = state)
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onClear != null) {
                    val clearSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .pressScale(clearSource, 0.96f)
                            .clip(pillShape)
                            .background(cs.error.copy(alpha = if (dark) 0.16f else 0.09f))
                            .border(0.75.dp, cs.error.copy(alpha = if (dark) 0.42f else 0.28f), pillShape)
                            .clickable(
                                interactionSource = clearSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                            ) { runAfterHide { onClear() } }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            clearLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.error,
                            maxLines = 1,
                        )
                    }
                }

                val cancelSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .pressScale(cancelSource, 0.96f)
                        .clip(pillShape)
                        .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                        .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                        .clickable(
                            interactionSource = cancelSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = dismiss,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "取消",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                    )
                }

                val confirmSource = remember { MutableInteractionSource() }
                Button(
                    onClick = { runAfterHide { onPick(LocalTime.of(state.hour, state.minute)) } },
                    interactionSource = confirmSource,
                    shape = pillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.15f)
                        .heightIn(min = 48.dp)
                        .pressScale(confirmSource, 0.96f),
                ) {
                    Text(
                        "确定",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** The times offered as one tap; any other goes through the clock face. */
internal val QuickTimes = listOf(LocalTime.of(9, 0), LocalTime.of(12, 0), LocalTime.of(18, 0), LocalTime.of(21, 0))

/** "09:30". */
fun timeLabel(t: LocalTime): String = "%02d:%02d".format(t.hour, t.minute)

/** Where [RescheduleDialog] puts the todos: a day, someday, or no day at all. */
private sealed interface DayChoice {
    data class On(val date: LocalDate) : DayChoice
    data object Someday : DayChoice
    data object Clear : DayChoice
}

/**
 * Emerald-themed Liquid Glass selection pill replacing muddy M3 [FilterChip]s across todo sheets,
 * quick-add rows and compact filter bars: crisp primaryContainer fill & hairline accent ring when
 * selected, quiet tonal surface when off, optional leading [icon], and tactile [pressScale] feedback.
 */
@Composable
internal fun SelectionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color? = null,
    tabular: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val accent = tint ?: cs.primary
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    val bg by animateColorAsState(
        when {
            selected && tint == null -> cs.primaryContainer
            selected -> accent.copy(alpha = if (dark) 0.26f else 0.14f)
            else -> cs.surfaceContainerHigh.copy(alpha = if (dark) 0.65f else 0.85f)
        },
        tween(160),
        label = "pillBg",
    )
    val borderColor by animateColorAsState(
        if (selected) accent.copy(alpha = if (dark) 0.72f else 0.62f) else cs.outlineVariant.copy(alpha = 0.8f),
        tween(160),
        label = "pillBorder",
    )
    val fg = when {
        selected && tint == null -> cs.onPrimaryContainer
        selected -> accent
        else -> cs.onSurface
    }
    Box(
        modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(shape)
            .semantics { this.selected = selected }
            .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .heightIn(min = 36.dp)
                .pressScale(source, 0.96f)
                .clip(shape)
                .background(bg)
                .border(if (selected) 1.2.dp else 0.75.dp, borderColor, shape)
                .padding(horizontal = 12.5.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (selected) fg else (tint ?: cs.onSurfaceVariant),
                    modifier = Modifier.size(14.5.dp),
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = if (tabular) MaterialTheme.typography.labelLarge.merge(NumberStyle) else MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 安排时间: Liquid Glass bottom sheet for picking the plan day (quick presets, calendar picker,
 * someday, or clear) and reminder time (quick presets or inline expandable clock dial without
 * stacked dialog nesting). Nothing commits until 确定.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RescheduleDialog(
    today: LocalDate,
    allowSomeday: Boolean,
    allowClear: Boolean,
    onPick: (date: LocalDate?, someday: Boolean, time: TimeChange) -> Unit,
    onDismiss: () -> Unit,
    current: LocalDate? = null,
    currentTime: LocalTime? = null,
    batch: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    var day by remember { mutableStateOf<DayChoice?>(current?.let { DayChoice.On(it) }) }
    var time by remember {
        mutableStateOf(
            if (batch) TimeChange.Keep else currentTime?.let { TimeChange.At(it) } ?: TimeChange.Clear,
        )
    }
    var pickingDate by remember { mutableStateOf(false) }
    var customClockOpen by remember { mutableStateOf(false) }
    var clockSeed by remember {
        mutableStateOf((time as? TimeChange.At)?.time ?: currentTime ?: LocalTime.of(9, 0))
    }
    var presetKey by remember { mutableIntStateOf(0) }
    val clockState = key(presetKey) {
        rememberTimePickerState(clockSeed.hour, clockSeed.minute, is24Hour = true)
    }
    val date = (day as? DayChoice.On)?.date
    val quickDates = remember(today) { distinctQuickDates(today) }

    LaunchedEffect(customClockOpen, clockState.hour, clockState.minute) {
        if (customClockOpen) {
            time = TimeChange.At(LocalTime.of(clockState.hour, clockState.minute))
            if (day !is DayChoice.On) day = DayChoice.On(today)
        }
    }

    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        val pillShape = RoundedCornerShape(50)

        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "安排时间",
                subtitle = if (batch) "批量调整所选待办的计划日与提醒" else "设定计划日期与到点提醒时刻",
                icon = Icons.Outlined.CalendarMonth,
                accent = cs.primary,
                closeDescription = "关闭",
                onClose = dismiss,
            )

            SheetGroupCard {
                Text(
                    "哪天",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    quickDates.forEach { (q, d) ->
                        SelectionPill(
                            label = q.label,
                            selected = date == d,
                            onClick = { day = DayChoice.On(d) },
                        )
                    }
                    val custom = date != null && quickDates.none { it.second == date }
                    SelectionPill(
                        label = if (custom) TodoViews.shortDate(date!!, today) else "选日期…",
                        selected = custom,
                        icon = Icons.Outlined.CalendarToday,
                        onClick = { pickingDate = true },
                        tabular = custom,
                    )
                    if (allowSomeday) {
                        SelectionPill(
                            label = "以后再说",
                            selected = day == DayChoice.Someday,
                            onClick = {
                                day = DayChoice.Someday
                                customClockOpen = false
                            },
                        )
                    }
                    if (allowClear) {
                        SelectionPill(
                            label = "不定日期",
                            selected = day == DayChoice.Clear,
                            onClick = {
                                day = DayChoice.Clear
                                customClockOpen = false
                            },
                        )
                    }
                }
            }

            SheetGroupCard {
                Text(
                    "几点 · 到点提醒",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    fun choose(t: TimeChange) {
                        customClockOpen = false
                        time = t
                        if (t is TimeChange.At) {
                            clockSeed = t.time
                            presetKey++
                            if (date == null) day = DayChoice.On(today)
                        }
                    }
                    if (batch) {
                        SelectionPill(
                            label = "保持原时间",
                            selected = !customClockOpen && time == TimeChange.Keep,
                            onClick = { choose(TimeChange.Keep) },
                        )
                    }
                    SelectionPill(
                        label = "不定时",
                        selected = !customClockOpen && time == TimeChange.Clear,
                        onClick = { choose(TimeChange.Clear) },
                    )
                    QuickTimes.forEach { qt ->
                        SelectionPill(
                            label = timeLabel(qt),
                            selected = !customClockOpen && time == TimeChange.At(qt),
                            onClick = { choose(TimeChange.At(qt)) },
                            tabular = true,
                        )
                    }
                    val other = (time as? TimeChange.At)?.time?.takeIf { it !in QuickTimes || customClockOpen }
                    SelectionPill(
                        label = other?.let(::timeLabel) ?: "其他时间…",
                        selected = other != null,
                        icon = Icons.Outlined.Schedule,
                        onClick = {
                            if (!customClockOpen) {
                                val target = (time as? TimeChange.At)?.time ?: currentTime ?: LocalTime.of(9, 0)
                                if (clockState.hour != target.hour || clockState.minute != target.minute) {
                                    clockSeed = target
                                    presetKey++
                                }
                            }
                            customClockOpen = !customClockOpen
                        },
                        tabular = other != null,
                    )
                }

                AnimatedVisibility(
                    visible = customClockOpen,
                    enter = if (reducedMotion) EnterTransition.None else expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = if (reducedMotion) ExitTransition.None else shrinkVertically(Motion.soft()) + fadeOut(tween(Motion.SHORT)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TimePicker(state = clockState)
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val cancelSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .pressScale(cancelSource, 0.96f)
                        .clip(pillShape)
                        .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                        .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                        .clickable(
                            interactionSource = cancelSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = dismiss,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "取消",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                    )
                }

                val confirmSource = remember { MutableInteractionSource() }
                Button(
                    enabled = day != null,
                    onClick = {
                        val chosenDay = day ?: return@Button
                        runAfterHide {
                            when (chosenDay) {
                                is DayChoice.On -> onPick(chosenDay.date, false, time)
                                DayChoice.Someday -> onPick(null, true, TimeChange.Clear)
                                DayChoice.Clear -> onPick(null, false, TimeChange.Clear)
                            }
                        }
                    },
                    interactionSource = confirmSource,
                    shape = pillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.15f)
                        .heightIn(min = 48.dp)
                        .pressScale(confirmSource, 0.96f),
                ) {
                    Text(
                        "确定",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }

    if (pickingDate) {
        DatePickDialog(
            initial = date ?: today,
            maxDate = null,
            onDismiss = { pickingDate = false },
            onPick = {
                pickingDate = false
                day = DayChoice.On(it)
            },
        )
    }
}
