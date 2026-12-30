package com.assetboard.ui.todo

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.assetboard.domain.todo.TodayProgress
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.SettingsAction
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.glassControlSurface
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Artistic header for the Todo tab: pairs a custom "SunCheckSeal" emblem with ink-washed serif
 * typography for "待办" on the left and the standard Glass action chips on the right. Stacks
 * actions cleanly onto a second row on narrow widths or large font scales so touch targets stay
 * at least 48dp and nothing clips.
 */
@Composable
internal fun TodoArtHeader(
    compact: Boolean,
    onCheckIn: () -> Unit,
    onToggleLayout: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val titleBrush = remember(dark) {
        if (dark) {
            Brush.verticalGradient(listOf(Color(0xFFF4FAF7), Color(0xFF9EE0CB)))
        } else {
            Brush.verticalGradient(listOf(Color(0xFF0E2B24), Color(0xFF1B5E4E), Color(0xFF2D7A66)))
        }
    }
    val inkColor = cs.primary
    val sparkColor = if (dark) AppTheme.extra.gilded.spark else cs.secondary

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        content = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SunCheckSeal(dark = dark)
                Spacer(Modifier.width(10.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = "待办",
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.5.sp,
                            brush = titleBrush,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .semantics { heading() }
                            .drawBehind {
                                val w = size.width
                                val h = size.height
                                val strokeH = 5.dp.toPx()
                                val baseY = h - 1.5.dp.toPx()
                                val inkPath = Path().apply {
                                    moveTo(-1.dp.toPx(), baseY)
                                    quadraticTo(
                                        w * 0.45f,
                                        baseY - strokeH * 0.55f,
                                        w + 4.dp.toPx(),
                                        baseY - strokeH * 0.85f,
                                    )
                                    quadraticTo(
                                        w * 0.48f,
                                        baseY + strokeH * 0.35f,
                                        -1.dp.toPx(),
                                        baseY + strokeH * 0.25f,
                                    )
                                    close()
                                }
                                drawPath(
                                    path = inkPath,
                                    brush = Brush.horizontalGradient(
                                        0f to inkColor.copy(alpha = if (dark) 0.26f else 0.22f),
                                        0.65f to inkColor.copy(alpha = if (dark) 0.14f else 0.11f),
                                        1f to Color.Transparent,
                                        startX = 0f,
                                        endX = w + 4.dp.toPx(),
                                    ),
                                )
                            },
                    )
                    Canvas(Modifier.padding(start = 2.dp, top = 4.dp).size(6.dp)) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val r = 2.1.dp.toPx()
                        val star = Path().apply {
                            moveTo(cx, cy - r)
                            quadraticTo(cx, cy, cx + r, cy)
                            quadraticTo(cx, cy, cx, cy + r)
                            quadraticTo(cx, cy, cx - r, cy)
                            quadraticTo(cx, cy, cx, cy - r)
                            close()
                        }
                        drawPath(star, sparkColor)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (compact) CompactCheckInPill(onClick = onCheckIn)
                HeaderAction(
                    if (compact) Icons.Outlined.DonutLarge else Icons.AutoMirrored.Outlined.FormatListBulleted,
                    if (compact) "显示转盘和习惯" else "切换为紧凑列表",
                    onToggleLayout,
                )
                HeaderAction(Icons.Outlined.Search, "搜索待办", onSearch)
                SettingsAction(onSettings)
            }
        },
    ) { children, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val titleBox = children[0].measure(loose)
        val buttons = children[1].measure(loose)
        val width = constraints.maxWidth
        val gutter = if (buttons.width > 0) 8.dp.roundToPx() else 0
        val available = width - buttons.width - gutter
        val stackActions = titleBox.width > available
        val topHeight = if (stackActions) titleBox.height else maxOf(titleBox.height, buttons.height)
        val stackGap = if (stackActions) 4.dp.roundToPx() else 0
        val height = topHeight + if (stackActions) stackGap + buttons.height else 0
        layout(width, height) {
            titleBox.placeRelative(0, (topHeight - titleBox.height) / 2)
            buttons.placeRelative(
                (width - buttons.width).coerceAtLeast(0),
                if (stackActions) topHeight + stackGap else (topHeight - buttons.height) / 2,
            )
        }
    }
}

/**
 * 48dp touch-target Liquid Glass capsule action chip for the compact Todo header's check-in shortcut,
 * visually matching the neighbouring 36dp [HeaderAction] circular chips.
 */
@Composable
private fun CompactCheckInPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pillShape = RoundedCornerShape(50)
    val style = glass
    Box(
        modifier
            .heightIn(min = 48.dp)
            .padding(end = 2.dp)
            .clip(pillShape)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .height(36.dp)
                .pressScale(source, 0.94f)
                .glassControlSurface(pillShape, style)
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                Icons.Outlined.TaskAlt,
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                "打卡",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * 34dp × 34dp seal emblem: a rounded-square emerald badge holding a 235° sunrise arc, a warm gold
 * star tucked into the upper-right opening, and an ascending rounded checkmark in the center.
 */
@Composable
private fun SunCheckSeal(dark: Boolean, modifier: Modifier = Modifier) {
    val sealShape = RoundedCornerShape(11.dp)
    val bgColors = remember(dark) {
        if (dark) {
            listOf(Color(0xFF1F4E42), Color(0xFF14352C))
        } else {
            listOf(Color(0xFF1B5E4E), Color(0xFF2D856F))
        }
    }
    val arcColor = if (dark) Color(0xFF8BD7C0) else Color(0xFFF6E7C1)
    val starColor = Color(0xFFE7C273)
    val checkColor = if (dark) Color(0xFFF2FAF7) else Color(0xFFFFFDF7)
    val borderMod = if (dark) {
        Modifier.border(0.9.dp, Color(0xFF8BD7C0).copy(alpha = 0.45f), sealShape)
    } else {
        Modifier.border(0.6.dp, Color(0x38FFFFFF), sealShape)
    }

    Box(
        modifier
            .size(34.dp)
            .clip(sealShape)
            .background(Brush.linearGradient(bgColors))
            .then(borderMod),
    ) {
        Canvas(Modifier.matchParentSize()) {
            // Subtle upper sheen for tactile depth.
            drawRect(
                Brush.verticalGradient(
                    listOf(
                        if (dark) Color(0x1EFFFFFF) else Color(0x36FFFFFF),
                        Color(0x00FFFFFF),
                    ),
                    startY = 0f,
                    endY = size.height * 0.48f,
                ),
            )
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension * 0.315f

            // 235° open sunrise arc leaving the upper-right quadrant open (~250° to +15°).
            drawArc(
                color = arcColor,
                startAngle = 15f,
                sweepAngle = 235f,
                useCenter = false,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            )

            // Warm gold star nestled in the upper-right opening (~-46°).
            val starAngle = Math.toRadians(-46.0)
            val starRadius = r * 1.02f
            val sx = cx + (starRadius * cos(starAngle)).toFloat()
            val sy = cy + (starRadius * sin(starAngle)).toFloat()
            val sr = 2.7.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0x52E7C273), Color(0x00E7C273)),
                    center = Offset(sx, sy),
                    radius = sr * 1.85f,
                ),
                radius = sr * 1.85f,
                center = Offset(sx, sy),
            )
            val starPath = Path().apply {
                moveTo(sx, sy - sr)
                quadraticTo(sx, sy, sx + sr, sy)
                quadraticTo(sx, sy, sx, sy + sr)
                quadraticTo(sx, sy, sx - sr, sy)
                quadraticTo(sx, sy, sx, sy - sr)
                close()
            }
            drawPath(starPath, starColor)

            // Ascending checkmark with smooth rounded join in the center.
            val checkPath = Path().apply {
                moveTo(cx - r * 0.44f, cy + r * 0.04f)
                lineTo(cx - r * 0.11f, cy + r * 0.36f)
                lineTo(cx + r * 0.50f, cy - r * 0.28f)
            }
            drawPath(
                path = checkPath,
                color = checkColor,
                style = Stroke(
                    width = 2.25.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

/**
 * Compact glass capsule progress bar for today's tasks.
 *
 * When today has no checklist items, renders the classic single liquid-water crystal tube.
 * When any of today's todos carry checklist items, expands seamlessly into a precision-aligned
 * dual-track glass capsule:
 * - Upper track (10dp, emerald aqua): top-level today todos (`待办`);
 * - Lower track (7.5dp, sky-teal mist): fine-grained steps where each checklist item counts as
 *   one small todo (`细项`).
 *
 * Both crystal tubes share exact left and right horizontal bounds via a custom [Layout].
 */
@Composable
internal fun TodayProgressBar(
    progress: TodayProgress,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val dual = progress.showDual
    val shape = RoundedCornerShape(if (dual) 18.dp else 16.dp)

    val todoTotal = progress.todoTotal.coerceAtLeast(0)
    val safeTodoDone = progress.todoDone.coerceIn(0, todoTotal)
    val todoTarget = if (todoTotal <= 0) 0f else (safeTodoDone.toFloat() / todoTotal).coerceIn(0f, 1f)
    val todoFraction by animateFloatAsState(
        targetValue = todoTarget,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow),
        label = "todayTodoProgress",
    )

    val itemTotal = progress.itemTotal.coerceAtLeast(0)
    val safeItemDone = progress.itemDone.coerceIn(0, itemTotal)
    val itemTarget = if (itemTotal <= 0) 0f else (safeItemDone.toFloat() / itemTotal).coerceIn(0f, 1f)
    val itemFraction by animateFloatAsState(
        targetValue = itemTarget,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow),
        label = "todayItemProgress",
    )

    val wavePhase = remember { Animatable(0.8f) }
    var lastTargets by remember { mutableStateOf(todoTarget to itemTarget) }
    LaunchedEffect(todoTarget, itemTarget, reducedMotion) {
        val nextTargets = todoTarget to itemTarget
        if (lastTargets != nextTargets) {
            lastTargets = nextTargets
            val hasFill = (todoTotal > 0 && todoTarget > 0f) || (dual && itemTotal > 0 && itemTarget > 0f)
            if (!reducedMotion && hasFill) {
                wavePhase.snapTo(0.8f)
                wavePhase.animateTo(
                    targetValue = 0.8f + (2.0 * PI).toFloat(),
                    animationSpec = tween(durationMillis = 820, easing = Motion.Decelerate),
                )
            }
        }
    }

    val todoFluidColors = remember(dark) {
        if (dark) {
            listOf(Color(0xFF1D6E5A), Color(0xFF45B696), Color(0xFF88E4C9), Color(0xFFC2F7E8))
        } else {
            listOf(Color(0xFF155748), Color(0xFF21866D), Color(0xFF42C7A3), Color(0xFF7CE8CC))
        }
    }
    val itemFluidColors = remember(dark) {
        if (dark) {
            listOf(Color(0xFF2A6296), Color(0xFF4C9BD4), Color(0xFF82CEF5), Color(0xFFC4ECFF))
        } else {
            listOf(Color(0xFF255F94), Color(0xFF3988C2), Color(0xFF62B6E6), Color(0xFF9EE0FA))
        }
    }
    val itemAccent = if (dark) Color(0xFF82CEF5) else Color(0xFF2B6FA8)
    val itemDoneBg = if (dark) Color(0xFF4C9BD4).copy(alpha = 0.24f) else Color(0xFF3988C2).copy(alpha = 0.14f)
    val itemDoneFg = if (dark) Color(0xFFC4ECFF) else Color(0xFF1F5485)
    val troughFill = cs.onSurface.copy(alpha = if (dark) 0.13f else 0.065f)
    val troughRim = cs.outlineVariant.copy(alpha = 0.55f)
    val todoAllDone = todoTotal > 0 && safeTodoDone == todoTotal
    val itemAllDone = itemTotal > 0 && safeItemDone == itemTotal
    val borderColor = if (todoAllDone && (!dual || itemAllDone)) {
        cs.primary.copy(alpha = if (dark) 0.45f else 0.34f)
    } else {
        cs.outlineVariant.copy(alpha = 0.6f)
    }

    val description = when {
        todoTotal == 0 -> "今日暂无待办"
        dual -> "今日待办已完成 $safeTodoDone 项，共 $todoTotal 项；含检查项细项已完成 $safeItemDone 项，共 $itemTotal 项"
        else -> "今日进度：已完成 $safeTodoDone 项，共 $todoTotal 项"
    }

    val containerModifier = modifier
        .fillMaxWidth()
        .heightIn(min = if (dual) 56.dp else 38.dp)
        .glass(shape, glass)
        .clip(shape)
        .border(0.6.dp, borderColor, shape)
        .semantics(mergeDescendants = true) { contentDescription = description }
        .padding(horizontal = 13.dp, vertical = 9.dp)

    if (!dual) {
        Row(
            modifier = containerModifier,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WaterDropBadge(
                    empty = todoTotal == 0,
                    allDone = todoAllDone,
                    active = safeTodoDone > 0,
                    dark = dark,
                )
                if (todoTotal == 0) {
                    Text(
                        text = "今日留白",
                        style = NumberStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                } else {
                    RatioText(
                        ratio = "$safeTodoDone/$todoTotal",
                        active = safeTodoDone > 0,
                        reducedMotion = reducedMotion,
                    )
                }
            }

            LiquidTube(
                empty = todoTotal <= 0,
                fraction = todoFraction,
                wavePhase = wavePhase.value,
                fluidColors = todoFluidColors,
                wave2Tint = Color(0xFFB8F7E6),
                troughFill = troughFill,
                troughRim = troughRim,
                dark = dark,
                modifier = Modifier.weight(1f).widthIn(min = 36.dp).height(12.dp),
            )

            if (todoTotal > 0) {
                ProgressEndBadge(
                    done = safeTodoDone,
                    total = todoTotal,
                    allDone = todoAllDone,
                    doneBg = cs.primaryContainer,
                    doneFg = cs.onPrimaryContainer,
                    activeColor = cs.primary,
                )
            }
        }
        return
    }

    // Dual-track layout: upper track for top-level todos, lower track for fine-grained steps.
    // Both crystal tubes share exact start and end X coordinates for crisp instrument alignment.
    Layout(
        modifier = containerModifier,
        content = {
            // 0: upper left
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WaterDropBadge(
                    empty = false,
                    allDone = todoAllDone,
                    active = safeTodoDone > 0,
                    dark = dark,
                    badgeSize = 15.dp,
                )
                Text(
                    text = "任务",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
                RatioText(
                    ratio = "$safeTodoDone/$todoTotal",
                    active = safeTodoDone > 0,
                    reducedMotion = reducedMotion,
                )
            }
            // 1: upper track
            LiquidTube(
                empty = false,
                fraction = todoFraction,
                wavePhase = wavePhase.value,
                fluidColors = todoFluidColors,
                wave2Tint = Color(0xFFB8F7E6),
                troughFill = troughFill,
                troughRim = troughRim,
                dark = dark,
                modifier = Modifier.height(10.dp),
            )
            // 2: upper right
            ProgressEndBadge(
                done = safeTodoDone,
                total = todoTotal,
                allDone = todoAllDone,
                doneBg = cs.primaryContainer,
                doneFg = cs.onPrimaryContainer,
                activeColor = cs.primary,
            )
            // 3: lower left
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SubStepBadge(
                    allDone = itemAllDone,
                    active = safeItemDone > 0,
                    accent = itemAccent,
                    dark = dark,
                    badgeSize = 15.dp,
                )
                Text(
                    text = "细项",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
                RatioText(
                    ratio = "$safeItemDone/$itemTotal",
                    active = safeItemDone > 0,
                    reducedMotion = reducedMotion,
                )
            }
            // 4: lower track (slimmer, phase-shifted sky-teal flow)
            LiquidTube(
                empty = false,
                fraction = itemFraction,
                wavePhase = wavePhase.value + 1.65f,
                fluidColors = itemFluidColors,
                wave2Tint = Color(0xFFD0F0FF),
                troughFill = troughFill,
                troughRim = troughRim,
                dark = dark,
                modifier = Modifier.height(7.5.dp),
            )
            // 5: lower right
            ProgressEndBadge(
                done = safeItemDone,
                total = itemTotal,
                allDone = itemAllDone,
                doneBg = itemDoneBg,
                doneFg = itemDoneFg,
                activeColor = itemAccent,
            )
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val colGap = 9.dp.roundToPx()
        val rowGap = 7.dp.roundToPx()
        val l1 = measurables[0].measure(loose)
        val r1 = measurables[2].measure(loose)
        val l2 = measurables[3].measure(loose)
        val r2 = measurables[5].measure(loose)
        val leftW = maxOf(l1.width, l2.width)
        val rightW = maxOf(r1.width, r2.width)
        val width = constraints.maxWidth
        val trackW = (width - leftW - rightW - colGap * 2).coerceAtLeast(36.dp.roundToPx())
        val trackConstraints = loose.copy(minWidth = trackW, maxWidth = trackW)
        val t1 = measurables[1].measure(trackConstraints)
        val t2 = measurables[4].measure(trackConstraints)

        val row1H = maxOf(l1.height, t1.height, r1.height)
        val row2H = maxOf(l2.height, t2.height, r2.height)
        val totalH = row1H + rowGap + row2H
        val trackX = leftW + colGap

        layout(width, totalH) {
            l1.placeRelative(0, (row1H - l1.height) / 2)
            t1.placeRelative(trackX, (row1H - t1.height) / 2)
            r1.placeRelative((width - r1.width).coerceAtLeast(trackX + trackW), (row1H - r1.height) / 2)

            val y2 = row1H + rowGap
            l2.placeRelative(0, y2 + (row2H - l2.height) / 2)
            t2.placeRelative(trackX, y2 + (row2H - t2.height) / 2)
            r2.placeRelative((width - r2.width).coerceAtLeast(trackX + trackW), y2 + (row2H - r2.height) / 2)
        }
    }
}

@Composable
private fun RatioText(ratio: String, active: Boolean, reducedMotion: Boolean) {
    val cs = MaterialTheme.colorScheme
    AnimatedContent(
        targetState = ratio,
        transitionSpec = {
            if (reducedMotion) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                fadeIn(tween(Motion.SHORT)) togetherWith fadeOut(tween(Motion.SHORT))
            }
        },
        label = "todayRatio",
    ) { text ->
        Text(
            text = text,
            style = NumberStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
            color = if (active) cs.onSurface else cs.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ProgressEndBadge(
    done: Int,
    total: Int,
    allDone: Boolean,
    doneBg: Color,
    doneFg: Color,
    activeColor: Color,
) {
    val cs = MaterialTheme.colorScheme
    if (allDone) {
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(doneBg)
                .padding(horizontal = 7.dp, vertical = 1.5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "已全清",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = doneFg,
                maxLines = 1,
                softWrap = false,
            )
        }
    } else {
        Text(
            text = "${done * 100 / total}%",
            style = NumberStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = if (done > 0) activeColor else cs.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun LiquidTube(
    empty: Boolean,
    fraction: Float,
    wavePhase: Float,
    fluidColors: List<Color>,
    wave2Tint: Color,
    troughFill: Color,
    troughRim: Color,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val radius = h / 2f
        val corner = CornerRadius(radius, radius)
        val tubePath = Path().apply {
            addRoundRect(RoundRect(0f, 0f, w, h, corner, corner, corner, corner))
        }

        // Recessed translucent crystal glass pipe trough
        drawRoundRect(
            color = troughFill,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = corner,
        )
        clipPath(tubePath) {
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color(0xFF000000).copy(alpha = if (dark) 0.16f else 0.06f),
                    0.45f to Color(0x00000000),
                    1f to Color(0xFFFFFFFF).copy(alpha = if (dark) 0.07f else 0.12f),
                    startY = 0f,
                    endY = h,
                ),
            )

            if (empty) {
                val shimmerY = h * 0.5f
                drawLine(
                    brush = Brush.horizontalGradient(
                        0f to Color(0x00000000),
                        0.20f to cs.primary.copy(alpha = if (dark) 0.24f else 0.15f),
                        0.50f to Color(0xFF7CE8CC).copy(alpha = if (dark) 0.36f else 0.24f),
                        0.80f to cs.primary.copy(alpha = if (dark) 0.24f else 0.15f),
                        1f to Color(0x00000000),
                        startX = 0f,
                        endX = w,
                    ),
                    start = Offset(radius * 0.8f, shimmerY),
                    end = Offset((w - radius * 0.8f).coerceAtLeast(radius * 0.8f), shimmerY),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            } else if (fraction > 0.002f) {
                val fillW = (w * fraction).coerceIn(h.coerceAtMost(w), w)
                val liquidPath = if (fraction >= 0.998f) {
                    tubePath
                } else {
                    Path().apply {
                        addRoundRect(RoundRect(0f, 0f, fillW, h, corner, corner, corner, corner))
                    }
                }

                clipPath(liquidPath) {
                    // 1. Multi-stop fluid base gradient
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = fluidColors,
                            startX = 0f,
                            endX = fillW.coerceAtLeast(h),
                        ),
                        topLeft = Offset.Zero,
                        size = Size(fillW, h),
                    )

                    // 2. Dual out-of-phase translucent sine wave ribbons
                    val step = 3.dp.toPx().coerceAtLeast(2f)
                    val twoPi = (2.0 * PI).toFloat()

                    val wave1Len = 36.dp.toPx()
                    val wave1BaseY = h * 0.48f
                    val wave1Amp = h * 0.21f
                    val wave1 = Path().apply {
                        moveTo(0f, wave1BaseY + sin(-wavePhase) * wave1Amp)
                        var x = step
                        while (x < fillW) {
                            lineTo(x, wave1BaseY + sin((x / wave1Len) * twoPi - wavePhase) * wave1Amp)
                            x += step
                        }
                        lineTo(fillW, wave1BaseY + sin((fillW / wave1Len) * twoPi - wavePhase) * wave1Amp)
                        lineTo(fillW, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(wave1, Color(0xFFFFFFFF).copy(alpha = 0.16f))

                    val wave2Len = 26.dp.toPx()
                    val wave2BaseY = h * 0.56f
                    val wave2Amp = h * 0.19f
                    val phase2 = wavePhase * 2f - 2.1f
                    val wave2 = Path().apply {
                        moveTo(0f, wave2BaseY + sin(-phase2) * wave2Amp)
                        var x = step
                        while (x < fillW) {
                            lineTo(x, wave2BaseY + sin((x / wave2Len) * twoPi - phase2) * wave2Amp)
                            x += step
                        }
                        lineTo(fillW, wave2BaseY + sin((fillW / wave2Len) * twoPi - phase2) * wave2Amp)
                        lineTo(fillW, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(wave2, wave2Tint.copy(alpha = 0.20f))

                    // 3. Soft specular surface refraction ribbon along the top
                    val ribbonH = (h * 0.14f).coerceIn(1.dp.toPx(), 1.5.dp.toPx())
                    val ribbonStart = h * 0.24f
                    val ribbonW = (fillW - h * 0.50f).coerceAtLeast(0f)
                    if (ribbonW > 2.dp.toPx()) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                0f to Color(0xFFFFFFFF).copy(alpha = 0.15f),
                                0.52f to Color(0xFFFFFFFF).copy(alpha = 0.48f),
                                1f to Color(0xFFFFFFFF).copy(alpha = 0.20f),
                                startX = ribbonStart,
                                endX = ribbonStart + ribbonW,
                            ),
                            topLeft = Offset(ribbonStart, h * 0.13f),
                            size = Size(ribbonW, ribbonH),
                            cornerRadius = CornerRadius(ribbonH / 2f, ribbonH / 2f),
                        )
                    }

                    // 4. Meniscus head glow + micro translucent bubbles when partially filled
                    if (fraction < 0.995f && h > 0f) {
                        val haloX = (fillW - h * 0.42f).coerceAtLeast(h * 0.35f)
                        val haloR = (h * 0.66f).coerceAtLeast(1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFFFFFFF).copy(alpha = if (dark) 0.42f else 0.36f),
                                    Color(0x00FFFFFF),
                                ),
                                center = Offset(haloX, h * 0.5f),
                                radius = haloR,
                            ),
                            radius = haloR,
                            center = Offset(haloX, h * 0.5f),
                        )

                        val arcInset = (h * 0.11f).coerceAtLeast(0.9.dp.toPx())
                        val arcR = (radius - arcInset).coerceAtLeast(1f)
                        val arcCx = (fillW - radius).coerceAtLeast(arcR)
                        drawArc(
                            color = Color(0xFFFFFFFF).copy(alpha = if (dark) 0.84f else 0.78f),
                            startAngle = -60f,
                            sweepAngle = 120f,
                            useCenter = false,
                            topLeft = Offset(arcCx - arcR, radius - arcR),
                            size = Size(arcR * 2f, arcR * 2f),
                            style = Stroke(width = 1.15.dp.toPx(), cap = StrokeCap.Round),
                        )

                        if (h >= 8.5.dp.toPx() && fillW >= h * 1.45f) {
                            val r1 = (h * 0.12f).coerceAtLeast(1.dp.toPx())
                            val bx1 = (fillW - h * 0.96f).coerceIn(r1 * 2f, fillW - h * 0.55f)
                            val by1 = h * 0.58f + sin(wavePhase + 0.5f) * (h * 0.08f)
                            drawCircle(Color(0xFFFFFFFF).copy(alpha = 0.28f), radius = r1, center = Offset(bx1, by1))
                            drawCircle(Color(0xFFFFFFFF).copy(alpha = 0.66f), radius = r1, center = Offset(bx1, by1), style = Stroke(width = 0.5.dp.toPx()))
                        }
                        if (h >= 9.5.dp.toPx() && fillW >= h * 2.15f) {
                            val r2 = (h * 0.085f).coerceAtLeast(0.85.dp.toPx())
                            val bx2 = (fillW - h * 1.68f).coerceIn(r2 * 2f, fillW - h * 1.18f)
                            val by2 = h * 0.36f + cos(wavePhase + 1.3f) * (h * 0.08f)
                            drawCircle(Color(0xFFFFFFFF).copy(alpha = 0.24f), radius = r2, center = Offset(bx2, by2))
                            drawCircle(Color(0xFFFFFFFF).copy(alpha = 0.58f), radius = r2, center = Offset(bx2, by2), style = Stroke(width = 0.45.dp.toPx()))
                        }
                    }
                }
            }
        }

        // Crisp hairline glass pipe inner rim
        val rimStroke = 0.65.dp.toPx()
        val inset = rimStroke / 2f
        val innerR = ((h - rimStroke) / 2f).coerceAtLeast(1f)
        drawRoundRect(
            color = troughRim,
            topLeft = Offset(inset, inset),
            size = Size((w - rimStroke).coerceAtLeast(1f), (h - rimStroke).coerceAtLeast(1f)),
            cornerRadius = CornerRadius(innerR, innerR),
            style = Stroke(width = rimStroke),
        )
    }
}

/**
 * Custom rounded-square check-node emblem paired with the fine-grained step track of
 * [TodayProgressBar], echoing the checklist nodes on cards below.
 */
@Composable
private fun SubStepBadge(
    allDone: Boolean,
    active: Boolean,
    accent: Color,
    dark: Boolean,
    badgeSize: Dp = 15.dp,
    modifier: Modifier = Modifier,
) {
    val gildedSpark = AppTheme.extra.gilded.spark
    Canvas(modifier.size(badgeSize)) {
        val w = size.width
        val h = size.height
        val pad = w * 0.11f
        val boxW = w - pad * 2f
        val boxH = h - pad * 2f
        val corner = CornerRadius(boxW * 0.30f, boxH * 0.30f)

        when {
            allDone -> {
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = if (dark) {
                            listOf(gildedSpark, Color(0xFF82CEF5), Color(0xFF2B6FA8))
                        } else {
                            listOf(Color(0xFFE7C273), Color(0xFF53ADE0), Color(0xFF255F94))
                        },
                        start = Offset(w * 0.85f, h * 0.12f),
                        end = Offset(w * 0.15f, h * 0.90f),
                    ),
                    topLeft = Offset(pad, pad),
                    size = Size(boxW, boxH),
                    cornerRadius = corner,
                )
            }
            active -> {
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = if (dark) {
                            listOf(Color(0xFF9EDBF9), Color(0xFF4C9BD4), Color(0xFF2A6296))
                        } else {
                            listOf(Color(0xFF72C5EE), Color(0xFF3988C2), Color(0xFF255F94))
                        },
                        start = Offset(w * 0.15f, h * 0.12f),
                        end = Offset(w * 0.85f, h * 0.90f),
                    ),
                    topLeft = Offset(pad, pad),
                    size = Size(boxW, boxH),
                    cornerRadius = corner,
                )
            }
            else -> {
                drawRoundRect(
                    color = accent.copy(alpha = if (dark) 0.18f else 0.10f),
                    topLeft = Offset(pad, pad),
                    size = Size(boxW, boxH),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = accent.copy(alpha = if (dark) 0.78f else 0.66f),
                    topLeft = Offset(pad, pad),
                    size = Size(boxW, boxH),
                    cornerRadius = corner,
                    style = Stroke(width = 1.15.dp.toPx()),
                )
            }
        }

        if (active || allDone) {
            val check = Path().apply {
                moveTo(w * 0.29f, h * 0.52f)
                lineTo(w * 0.44f, h * 0.67f)
                lineTo(w * 0.72f, h * 0.36f)
            }
            drawPath(
                path = check,
                color = Color.White,
                style = Stroke(width = 1.55.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        } else {
            val lineColor = accent.copy(alpha = if (dark) 0.80f else 0.65f)
            val strokeW = 1.1.dp.toPx()
            drawLine(lineColor, Offset(w * 0.32f, h * 0.43f), Offset(w * 0.68f, h * 0.43f), strokeW, StrokeCap.Round)
            drawLine(lineColor.copy(alpha = 0.65f), Offset(w * 0.32f, h * 0.60f), Offset(w * 0.57f, h * 0.60f), strokeW, StrokeCap.Round)
        }
    }
}

/**
 * Custom liquid water-droplet / ripple emblem paired with [TodayProgressBar]:
 * - Empty: calm concentric water ripple with a soft center dew bead
 * - In progress: translucent emerald-aqua teardrop with a curved specular highlight
 * - All done: warm gold & emerald droplet crowned with a tiny 4-point star spark
 */
@Composable
private fun WaterDropBadge(
    empty: Boolean,
    allDone: Boolean,
    active: Boolean,
    dark: Boolean,
    badgeSize: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val gildedSpark = AppTheme.extra.gilded.spark
    Canvas(modifier.size(badgeSize)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        if (empty) {
            val rippleColor = cs.primary
            drawCircle(
                color = rippleColor.copy(alpha = if (dark) 0.30f else 0.20f),
                radius = w * 0.42f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                color = rippleColor.copy(alpha = if (dark) 0.44f else 0.30f),
                radius = w * 0.26f,
                center = Offset(cx, cy),
                style = Stroke(width = 0.85.dp.toPx()),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (dark) Color(0xFFB5F2E0) else Color(0xFF56C9A8),
                        rippleColor.copy(alpha = if (dark) 0.72f else 0.56f),
                    ),
                    center = Offset(cx - 0.6.dp.toPx(), cy - 0.6.dp.toPx()),
                    radius = 2.4.dp.toPx(),
                ),
                radius = 2.1.dp.toPx(),
                center = Offset(cx, cy),
            )
            return@Canvas
        }

        val shiftX = if (allDone) -0.8.dp.toPx() else 0f
        val dropCx = cx + shiftX
        val dropPath = Path().apply {
            moveTo(dropCx, h * 0.09f)
            cubicTo(
                dropCx + w * 0.08f, h * 0.28f,
                dropCx + w * 0.36f, h * 0.46f,
                dropCx + w * 0.34f, h * 0.66f,
            )
            cubicTo(
                dropCx + w * 0.32f, h * 0.86f,
                dropCx + w * 0.16f, h * 0.93f,
                dropCx, h * 0.93f,
            )
            cubicTo(
                dropCx - w * 0.16f, h * 0.93f,
                dropCx - w * 0.32f, h * 0.86f,
                dropCx - w * 0.34f, h * 0.66f,
            )
            cubicTo(
                dropCx - w * 0.36f, h * 0.46f,
                dropCx - w * 0.08f, h * 0.28f,
                dropCx, h * 0.09f,
            )
            close()
        }

        when {
            allDone -> {
                drawPath(
                    path = dropPath,
                    brush = Brush.linearGradient(
                        colors = if (dark) {
                            listOf(gildedSpark, Color(0xFF7BE4C6), Color(0xFF28967A))
                        } else {
                            listOf(Color(0xFFE7C273), Color(0xFF39B996), Color(0xFF176150))
                        },
                        start = Offset(dropCx + w * 0.25f, h * 0.12f),
                        end = Offset(dropCx - w * 0.25f, h * 0.92f),
                    ),
                )
            }
            active -> {
                drawPath(
                    path = dropPath,
                    brush = Brush.linearGradient(
                        colors = if (dark) {
                            listOf(Color(0xFFBDF6E6), Color(0xFF4EC2A2), Color(0xFF1E705B))
                        } else {
                            listOf(Color(0xFF72E6C7), Color(0xFF249176), Color(0xFF155748))
                        },
                        start = Offset(dropCx - w * 0.15f, h * 0.10f),
                        end = Offset(dropCx + w * 0.25f, h * 0.92f),
                    ),
                )
            }
            else -> {
                drawPath(
                    path = dropPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            cs.primary.copy(alpha = if (dark) 0.22f else 0.14f),
                            cs.primary.copy(alpha = if (dark) 0.42f else 0.30f),
                        ),
                        startY = h * 0.10f,
                        endY = h * 0.93f,
                    ),
                )
                drawPath(
                    path = dropPath,
                    color = cs.primary.copy(alpha = if (dark) 0.78f else 0.68f),
                    style = Stroke(width = 1.15.dp.toPx(), join = StrokeJoin.Round),
                )
            }
        }

        // Delicate specular water reflection on the lower-left belly
        val gleam = Path().apply {
            moveTo(dropCx - w * 0.17f, h * 0.56f)
            quadraticTo(dropCx - w * 0.19f, h * 0.71f, dropCx - w * 0.08f, h * 0.78f)
        }
        drawPath(
            path = gleam,
            color = Color(0xFFFFFFFF).copy(alpha = if (active || allDone) 0.76f else 0.55f),
            style = Stroke(width = 1.05.dp.toPx(), cap = StrokeCap.Round),
        )

        if (allDone) {
            val sx = w * 0.79f
            val sy = h * 0.24f
            val sr = 2.6.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x66E7C273), Color(0x00E7C273)),
                    center = Offset(sx, sy),
                    radius = sr * 1.7f,
                ),
                radius = sr * 1.7f,
                center = Offset(sx, sy),
            )
            val star = Path().apply {
                moveTo(sx, sy - sr)
                quadraticTo(sx, sy, sx + sr, sy)
                quadraticTo(sx, sy, sx, sy + sr)
                quadraticTo(sx, sy, sx - sr, sy)
                quadraticTo(sx, sy, sx, sy - sr)
                close()
            }
            drawPath(star, if (dark) gildedSpark else Color(0xFFE7C273))
        }
    }
}

/**
 * Refined pocket button for opening the project lists sheet. Supports a compact 42dp default
 * beneath the daily check-in battery as well as taller sidebar layouts (e.g. 50dp on wide
 * screens). Stays clean translucent glass when inactive, and adopts a calm deep-gem gradient
 * surface with a directional specular bevel and a single entrance sheen sweep when a custom list
 * is active (eliminating continuous 60fps infinite border animations).
 */
@Composable
internal fun ListsPocketButton(
    count: Int,
    accents: List<Color>,
    activeAccent: Color?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 42.dp,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val isActive = activeAccent != null
    val spacious = height >= 48.dp
    val cornerRadius = if (spacious) 17.dp else 15.dp
    val shape = RoundedCornerShape(cornerRadius)
    val source = remember { MutableInteractionSource() }
    val leadColor = activeAccent ?: cs.primary

    val sheenAnim = remember { Animatable(0f) }
    var lastAccent by remember { mutableStateOf(activeAccent) }
    LaunchedEffect(activeAccent, reducedMotion) {
        if (activeAccent != null && activeAccent != lastAccent && !reducedMotion) {
            sheenAnim.snapTo(0f)
            sheenAnim.animateTo(1f, tween(durationMillis = 760, easing = Motion.Decelerate))
        } else {
            sheenAnim.snapTo(if (activeAccent != null) 1f else 0f)
        }
        lastAccent = activeAccent
    }

    val gemColors = remember(activeAccent, dark) {
        if (activeAccent != null) {
            val anchor = Color(0xFF0C221C)
            listOf(
                lerp(activeAccent, anchor, if (dark) 0.50f else 0.24f),
                lerp(activeAccent, anchor, if (dark) 0.36f else 0.10f),
                lerp(activeAccent, Color(0xFF1F6E5A), if (dark) 0.42f else 0.22f),
            )
        } else {
            emptyList()
        }
    }

    val surfaceModifier = if (activeAccent != null) {
        val rimHighlight = lerp(activeAccent, Color.White, 0.45f)
        val rimMid = activeAccent.copy(alpha = 0.72f)
        val rimLow = Color.White.copy(alpha = 0.24f)
        Modifier
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = activeAccent.copy(alpha = if (dark) 0.38f else 0.28f),
                spotColor = activeAccent.copy(alpha = if (dark) 0.44f else 0.34f),
            )
            .clip(shape)
            .drawWithContent {
                val w = size.width
                val h = size.height
                if (w > 0f && h > 0f) {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = gemColors,
                            start = Offset(0f, 0f),
                            end = Offset(w, h),
                        ),
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.16f),
                            0.45f to Color.Transparent,
                            startY = 0f,
                            endY = h,
                        ),
                    )
                    if (w > 0f && h > 0f) {
                        val glowR = (w * 0.48f).coerceAtLeast(1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(rimHighlight.copy(alpha = 0.20f), Color.Transparent),
                                center = Offset(w * 0.88f, h * 0.12f),
                                radius = glowR,
                            ),
                            radius = glowR,
                            center = Offset(w * 0.88f, h * 0.12f),
                        )
                    }
                    val sweep = sheenAnim.value
                    if (sweep > 0f && sweep < 1f) {
                        val sheenCx = w * (-0.30f + sweep * 1.60f)
                        val halfSpanX = (w * 0.26f).coerceAtLeast(24.dp.toPx())
                        val slantY = h * 0.32f
                        drawRect(
                            brush = Brush.linearGradient(
                                0.00f to Color.Transparent,
                                0.50f to Color.White.copy(alpha = 0.22f * (1f - sweep * 0.4f)),
                                1.00f to Color.Transparent,
                                start = Offset(sheenCx - halfSpanX, h * 0.5f - slantY),
                                end = Offset(sheenCx + halfSpanX, h * 0.5f + slantY),
                            ),
                        )
                    }
                }

                drawContent()

                // Restrained directional bevel rim instead of a continuous spinning rainbow border
                val strokePx = 1.15.dp.toPx()
                val half = strokePx / 2f
                val cr = (cornerRadius.toPx() - half).coerceAtLeast(1f)
                drawRoundRect(
                    brush = Brush.linearGradient(
                        0.0f to rimHighlight.copy(alpha = 0.82f),
                        0.48f to rimMid,
                        1.0f to rimLow,
                        start = Offset.Zero,
                        end = Offset(w, h),
                    ),
                    topLeft = Offset(half, half),
                    size = Size((w - strokePx).coerceAtLeast(1f), (h - strokePx).coerceAtLeast(1f)),
                    cornerRadius = CornerRadius(cr, cr),
                    style = Stroke(width = strokePx),
                )
            }
    } else {
        Modifier
            .glass(shape = shape, style = glass, tint = Color.Unspecified)
            .clip(shape)
            .border(0.75.dp, cs.outlineVariant.copy(alpha = 0.7f), shape)
    }

    val badgeSize = if (spacious) 30.dp else 26.dp
    val titleFontSize = if (spacious) 15.sp else 13.5.sp
    val countFontSize = if (spacious) 12.5.sp else 11.5.sp
    val chevronSize = if (spacious) 18.dp else 16.dp

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .pressScale(source, 0.96f)
                .then(surfaceModifier)
                .padding(
                    start = if (spacious) 11.dp else 8.dp,
                    end = if (spacious) 10.dp else 7.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ListsFolderBadge(
                leadColor = leadColor,
                tabAccent = activeAccent ?: accents.firstOrNull(),
                dark = dark,
                active = isActive,
                size = badgeSize,
            )
            Spacer(Modifier.width(if (spacious) 9.dp else 7.dp))
            Text(
                text = "清单",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = titleFontSize,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                ),
                color = if (isActive) Color.White else cs.onSurface,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.weight(1f))
            val hasAccentBadge = count > 0 || isActive
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        when {
                            isActive -> Color.White.copy(alpha = 0.24f)
                            hasAccentBadge -> leadColor.copy(alpha = if (dark) 0.22f else 0.12f)
                            else -> cs.onSurface.copy(alpha = if (dark) 0.10f else 0.07f)
                        },
                    )
                    .widthIn(min = if (spacious) 24.dp else 20.dp)
                    .padding(
                        horizontal = if (spacious) 7.dp else 6.dp,
                        vertical = if (spacious) 2.dp else 1.5.dp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = count.toString(),
                    style = NumberStyle.copy(
                        fontSize = countFontSize,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    ),
                    color = when {
                        isActive -> Color.White
                        hasAccentBadge -> leadColor
                        else -> cs.onSurfaceVariant
                    },
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Spacer(Modifier.width(2.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = if (isActive) Color.White.copy(alpha = 0.92f) else cs.onSurfaceVariant.copy(alpha = 0.78f),
                modifier = Modifier.size(chevronSize),
            )
        }
    }
}

/**
 * Custom layered archive/folder-card emblem for [ListsPocketButton]: a soft rounded tinted tile
 * (or frosted white glass when [active]) framing a back slanted index tab tucked behind a crisp
 * stroked folder card with an upper-left ear and two proportioned lines.
 */
@Composable
private fun ListsFolderBadge(
    leadColor: Color,
    tabAccent: Color?,
    dark: Boolean,
    active: Boolean = false,
    size: Dp = 26.dp,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val gildedSpark = AppTheme.extra.gilded.spark
    val tileShape = RoundedCornerShape(if (size >= 30.dp) 9.dp else 8.dp)

    val tileModifier = if (active) {
        Modifier
            .background(Color.White.copy(alpha = 0.22f))
            .border(0.8.dp, Color.White.copy(alpha = 0.50f), tileShape)
    } else {
        Modifier
            .background(
                Brush.linearGradient(
                    listOf(
                        leadColor.copy(alpha = if (dark) 0.22f else 0.15f),
                        leadColor.copy(alpha = if (dark) 0.09f else 0.06f),
                    ),
                ),
            )
            .border(0.7.dp, leadColor.copy(alpha = if (dark) 0.34f else 0.22f), tileShape)
    }

    Box(
        modifier
            .size(size)
            .clip(tileShape)
            .then(tileModifier),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = this.size.width
            val h = this.size.height

            // Back layer: slanted-corner index tab peeking above the upper-right
            val backTab = Path().apply {
                moveTo(w * 0.39f, h * 0.39f)
                lineTo(w * 0.45f, h * 0.23f)
                quadraticTo(w * 0.47f, h * 0.19f, w * 0.52f, h * 0.19f)
                lineTo(w * 0.73f, h * 0.19f)
                quadraticTo(w * 0.79f, h * 0.19f, w * 0.79f, h * 0.25f)
                lineTo(w * 0.79f, h * 0.40f)
                close()
            }
            when {
                active -> {
                    drawPath(
                        path = backTab,
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFFF0C2), Color(0xFFF6D98B)),
                            start = Offset(w * 0.42f, h * 0.19f),
                            end = Offset(w * 0.79f, h * 0.40f),
                        ),
                    )
                }
                tabAccent != null -> {
                    drawPath(
                        path = backTab,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                tabAccent.copy(alpha = if (dark) 0.92f else 0.88f),
                                tabAccent.copy(alpha = if (dark) 0.68f else 0.65f),
                            ),
                            start = Offset(w * 0.42f, h * 0.19f),
                            end = Offset(w * 0.79f, h * 0.40f),
                        ),
                    )
                }
                else -> {
                    drawPath(
                        path = backTab,
                        brush = Brush.linearGradient(
                            colors = if (dark) {
                                listOf(gildedSpark, Color(0xFFD6A84E))
                            } else {
                                listOf(gildedSpark, Color(0xFFC9983E))
                            },
                            start = Offset(w * 0.42f, h * 0.19f),
                            end = Offset(w * 0.79f, h * 0.40f),
                        ),
                    )
                }
            }

            // Front layer: rounded folder card with a delicate upper-left ear
            val l = w * 0.19f
            val r = w * 0.81f
            val tabT = h * 0.26f
            val bodyT = h * 0.37f
            val b = h * 0.80f
            val cr = (w * 0.08f).coerceAtLeast(1.8.dp.toPx())
            val tabEnd = w * 0.44f
            val stepX = w * 0.50f
            val frontCard = Path().apply {
                moveTo(l, tabT + cr)
                quadraticTo(l, tabT, l + cr, tabT)
                lineTo(tabEnd - cr * 0.45f, tabT)
                quadraticTo(tabEnd + cr * 0.35f, tabT, stepX, bodyT)
                lineTo(r - cr, bodyT)
                quadraticTo(r, bodyT, r, bodyT + cr)
                lineTo(r, b - cr)
                quadraticTo(r, b, r - cr, b)
                lineTo(l + cr, b)
                quadraticTo(l, b, l, b - cr)
                close()
            }

            drawPath(
                path = frontCard,
                color = if (active) {
                    Color.White.copy(alpha = 0.18f)
                } else {
                    cs.surface.copy(alpha = if (dark) 0.78f else 0.90f)
                },
            )
            drawPath(
                path = frontCard,
                color = if (active) Color.White else leadColor,
                style = Stroke(
                    width = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )

            // Two proportioned micro-lines inside the folder card
            val lineStroke = 1.25.dp.toPx()
            val primaryLine = if (active) Color.White else leadColor.copy(alpha = 0.88f)
            val secondaryLine = if (active) Color.White.copy(alpha = 0.78f) else leadColor.copy(alpha = 0.56f)
            drawLine(
                color = primaryLine,
                start = Offset(w * 0.33f, h * 0.54f),
                end = Offset(w * 0.67f, h * 0.54f),
                strokeWidth = lineStroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = secondaryLine,
                start = Offset(w * 0.33f, h * 0.67f),
                end = Offset(w * 0.56f, h * 0.67f),
                strokeWidth = lineStroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

/**
 * M3 Expressive segmented card shape for grouped todo rows:
 * - Solo item: 18dp on all corners
 * - First item: 18dp top, 7dp bottom
 * - Middle item: 7dp top and bottom
 * - Last item: 7dp top, 18dp bottom
 */
internal fun segmentedTodoShape(first: Boolean, last: Boolean): RoundedCornerShape {
    val outer = 18.dp
    val inner = 7.dp
    val top = if (first) outer else inner
    val bottom = if (last) outer else inner
    return RoundedCornerShape(
        topStart = top,
        topEnd = top,
        bottomEnd = bottom,
        bottomStart = bottom,
    )
}
