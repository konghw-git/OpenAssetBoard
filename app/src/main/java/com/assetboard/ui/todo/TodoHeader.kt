package com.assetboard.ui.todo

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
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
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.SettingsAction
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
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
                if (compact) TextButton(onClick = onCheckIn) { Text("打卡") }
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
                        Color(if (dark) 0x1EFFFFFF else 0x36FFFFFF),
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
 * Compact glass capsule progress bar for today's tasks. Renders a continuous liquid-water flow
 * inside a recessed crystal tube with dual translucent sine waves, top specular ribbon, meniscus
 * glow, and micro bubbles, paired with a custom water-droplet status emblem on the left.
 */
@Composable
internal fun TodayProgressBar(
    done: Int,
    total: Int,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val shape = RoundedCornerShape(16.dp)
    val safeDone = done.coerceIn(0, total.coerceAtLeast(0))
    val targetFraction = if (total <= 0) 0f else (safeDone.toFloat() / total).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow),
        label = "todayProgress",
    )
    val shouldFlow = !reducedMotion && total > 0 && targetFraction > 0f
    val wavePhaseState = if (shouldFlow) {
        val transition = rememberInfiniteTransition(label = "waterFlow")
        transition.animateFloat(
            initialValue = 0.8f,
            targetValue = 0.8f + (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wavePhase",
        )
    } else {
        null
    }
    val fluidColors = remember(dark) {
        if (dark) {
            listOf(Color(0xFF1D6E5A), Color(0xFF45B696), Color(0xFF88E4C9), Color(0xFFC2F7E8))
        } else {
            listOf(Color(0xFF155748), Color(0xFF21866D), Color(0xFF42C7A3), Color(0xFF7CE8CC))
        }
    }
    val troughFill = cs.onSurface.copy(alpha = if (dark) 0.13f else 0.065f)
    val troughRim = cs.outlineVariant.copy(alpha = 0.55f)
    val allDone = total > 0 && safeDone == total

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .glass(shape, glass)
            .clip(shape)
            .border(0.6.dp, cs.outlineVariant.copy(alpha = 0.6f), shape)
            .semantics(mergeDescendants = true) {
                contentDescription = if (total == 0) {
                    "今日暂无待办"
                } else {
                    "今日进度：已完成 $safeDone 项，共 $total 项"
                }
            }
            .padding(horizontal = 13.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WaterDropBadge(
                empty = total == 0,
                allDone = allDone,
                active = safeDone > 0,
                dark = dark,
            )
            if (total == 0) {
                Text(
                    text = "今日留白",
                    style = NumberStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            } else {
                AnimatedContent(
                    targetState = "$safeDone/$total",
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
                        color = if (safeDone > 0) cs.onSurface else cs.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        Canvas(Modifier.weight(1f).widthIn(min = 36.dp).height(12.dp)) {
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

                if (total <= 0) {
                    // Calm shallow waterbed with a gentle horizontal shimmer ribbon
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
                } else if (animatedFraction > 0.002f) {
                    val wavePhase = wavePhaseState?.value ?: 0.8f
                    val fillW = (w * animatedFraction).coerceIn(h.coerceAtMost(w), w)
                    val liquidPath = if (animatedFraction >= 0.998f) {
                        tubePath
                    } else {
                        Path().apply {
                            addRoundRect(RoundRect(0f, 0f, fillW, h, corner, corner, corner, corner))
                        }
                    }

                    clipPath(liquidPath) {
                        // 1. Multi-stop emerald-aqua fluid base gradient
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
                        drawPath(wave2, Color(0xFFB8F7E6).copy(alpha = 0.20f))

                        // 3. Soft specular surface refraction ribbon along the top
                        val ribbonH = 1.5.dp.toPx()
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
                                topLeft = Offset(ribbonStart, 1.5.dp.toPx()),
                                size = Size(ribbonW, ribbonH),
                                cornerRadius = CornerRadius(ribbonH / 2f, ribbonH / 2f),
                            )
                        }

                        // 4. Meniscus head glow + micro translucent bubbles when partially filled
                        if (animatedFraction < 0.995f) {
                            val haloX = (fillW - h * 0.42f).coerceAtLeast(h * 0.35f)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color(0xFFFFFFFF).copy(alpha = if (dark) 0.42f else 0.36f),
                                        Color(0x00FFFFFF),
                                    ),
                                    center = Offset(haloX, h * 0.5f),
                                    radius = h * 0.66f,
                                ),
                                radius = h * 0.66f,
                                center = Offset(haloX, h * 0.5f),
                            )

                            val arcInset = 1.25.dp.toPx()
                            val arcR = (radius - arcInset).coerceAtLeast(1f)
                            val arcCx = (fillW - radius).coerceAtLeast(arcR)
                            drawArc(
                                color = Color(0xFFFFFFFF).copy(alpha = if (dark) 0.84f else 0.78f),
                                startAngle = -60f,
                                sweepAngle = 120f,
                                useCenter = false,
                                topLeft = Offset(arcCx - arcR, radius - arcR),
                                size = Size(arcR * 2f, arcR * 2f),
                                style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round),
                            )

                            if (fillW >= h * 1.45f) {
                                val r1 = 1.4.dp.toPx()
                                val bx1 = (fillW - h * 0.96f).coerceIn(r1 * 2f, fillW - h * 0.55f)
                                val by1 = h * 0.58f + sin(wavePhase + 0.5f) * (h * 0.08f)
                                drawCircle(
                                    color = Color(0xFFFFFFFF).copy(alpha = 0.28f),
                                    radius = r1,
                                    center = Offset(bx1, by1),
                                )
                                drawCircle(
                                    color = Color(0xFFFFFFFF).copy(alpha = 0.66f),
                                    radius = r1,
                                    center = Offset(bx1, by1),
                                    style = Stroke(width = 0.55.dp.toPx()),
                                )
                            }
                            if (fillW >= h * 2.15f) {
                                val r2 = 1.0.dp.toPx()
                                val bx2 = (fillW - h * 1.68f).coerceIn(r2 * 2f, fillW - h * 1.18f)
                                val by2 = h * 0.36f + cos(wavePhase + 1.3f) * (h * 0.08f)
                                drawCircle(
                                    color = Color(0xFFFFFFFF).copy(alpha = 0.24f),
                                    radius = r2,
                                    center = Offset(bx2, by2),
                                )
                                drawCircle(
                                    color = Color(0xFFFFFFFF).copy(alpha = 0.58f),
                                    radius = r2,
                                    center = Offset(bx2, by2),
                                    style = Stroke(width = 0.5.dp.toPx()),
                                )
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

        if (total > 0) {
            if (allDone) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(cs.primaryContainer)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "已全清",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = cs.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            } else {
                Text(
                    text = "${safeDone * 100 / total}%",
                    style = NumberStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                    color = if (safeDone > 0) cs.primary else cs.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * 16dp custom liquid water-droplet / ripple emblem paired with [TodayProgressBar]:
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
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val gildedSpark = AppTheme.extra.gilded.spark
    Canvas(modifier.size(16.dp)) {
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
 * Refined pocket button for opening the project lists deck. Supports a compact 42dp default
 * beneath the daily check-in battery as well as taller sidebar layouts (e.g. 50dp on wide
 * screens). Stays clean translucent glass when inactive, and transforms into a luminous
 * flowing-light gem pill with rotating multi-color border and sweeping diagonal sheen when a
 * custom list view is active.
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

    val glowStates = if (isActive && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "listsPocketFlow")
        val angle = transition.animateFloat(
            initialValue = 35f,
            targetValue = 395f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "borderAngle",
        )
        val sheenPhase = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "sheenPhase",
        )
        angle to sheenPhase
    } else {
        null
    }

    val gemColors = remember(activeAccent) {
        if (activeAccent != null) {
            listOf(
                lerp(activeAccent, Color(0xFF0E2B24), 0.20f),
                activeAccent,
                lerp(activeAccent, Color(0xFF47C7A8), 0.35f),
            )
        } else {
            emptyList()
        }
    }
    val borderStops = remember(activeAccent) {
        if (activeAccent != null) {
            val accentGlow = lerp(activeAccent, Color(0xFFFFFFFF), 0.25f)
            arrayOf(
                0.00f to Color(0xFFFFFFFF).copy(alpha = 0.85f),
                0.16f to Color(0xFFF6E7C1),
                0.34f to Color(0xFF8EF0D6),
                0.52f to activeAccent.copy(alpha = 0.88f),
                0.68f to Color(0xFFFFFFFF).copy(alpha = 0.85f),
                0.84f to Color(0xFF8EF0D6).copy(alpha = 0.92f),
                0.93f to accentGlow,
                1.00f to Color(0xFFFFFFFF).copy(alpha = 0.85f),
            )
        } else {
            emptyArray()
        }
    }

    val surfaceModifier = if (activeAccent != null) {
        Modifier
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = activeAccent.copy(alpha = 0.45f),
                spotColor = activeAccent.copy(alpha = 0.50f),
            )
            .clip(shape)
            .drawWithContent {
                val w = size.width
                val h = size.height
                val borderAngle = glowStates?.first?.value ?: 35f
                if (w > 0f && h > 0f) {
                    val sheenProgress = glowStates?.second?.value?.let { phase ->
                        -0.35f + ((phase + 0.45294118f) % 1f) * 1.70f
                    } ?: 0.42f

                    // Rich multi-stop diagonal gem surface
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = gemColors,
                            start = Offset(0f, h * 0.10f),
                            end = Offset(w, h * 0.90f),
                        ),
                    )

                    // Subtle top crystal sheen + warm-gold / mint corner glow
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color(0xFFFFFFFF).copy(alpha = 0.16f),
                            0.44f to Color(0x00FFFFFF),
                            startY = 0f,
                            endY = h,
                        ),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFF6E7C1).copy(alpha = 0.18f), Color(0x00F6E7C1)),
                            center = Offset(w * 0.86f, h * 0.14f),
                            radius = w * 0.46f,
                        ),
                        radius = w * 0.46f,
                        center = Offset(w * 0.86f, h * 0.14f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF8EF0D6).copy(alpha = 0.16f), Color(0x008EF0D6)),
                            center = Offset(w * 0.14f, h * 0.92f),
                            radius = w * 0.44f,
                        ),
                        radius = w * 0.44f,
                        center = Offset(w * 0.14f, h * 0.92f),
                    )

                    // Sweeping diagonal iridescent sheen band
                    val sheenCx = w * sheenProgress
                    val halfSpanX = (w * 0.22f).coerceAtLeast(24.dp.toPx())
                    val slantY = h * 0.32f
                    drawRect(
                        brush = Brush.linearGradient(
                            0.00f to Color(0x00FFFFFF),
                            0.26f to Color(0xFFF6E7C1).copy(alpha = 0.12f),
                            0.50f to Color(0xFFFFFFFF).copy(alpha = 0.22f),
                            0.74f to Color(0xFF8EF0D6).copy(alpha = 0.14f),
                            1.00f to Color(0x00FFFFFF),
                            start = Offset(sheenCx - halfSpanX, h * 0.5f - slantY),
                            end = Offset(sheenCx + halfSpanX, h * 0.5f + slantY),
                        ),
                    )
                }

                drawContent()

                // Rotating 1.8dp multi-color flowing-light border
                val strokePx = 1.8.dp.toPx()
                if (w > strokePx * 2f && h > strokePx * 2f) {
                    val cornerPx = cornerRadius.toPx()
                    val innerCornerPx = (cornerPx - strokePx).coerceAtLeast(0f)
                    val innerPath = Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = strokePx,
                                top = strokePx,
                                right = w - strokePx,
                                bottom = h - strokePx,
                                cornerRadius = CornerRadius(innerCornerPx, innerCornerPx),
                            ),
                        )
                    }
                    val center = Offset(w / 2f, h / 2f)
                    val sweepRadius = hypot(w, h) * 0.55f
                    clipPath(innerPath, clipOp = ClipOp.Difference) {
                        rotate(degrees = borderAngle, pivot = center) {
                            drawCircle(
                                brush = Brush.sweepGradient(
                                    *borderStops,
                                    center = center,
                                ),
                                radius = sweepRadius,
                                center = center,
                            )
                        }
                    }
                }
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

    Row(
        modifier = modifier
            .height(height)
            .pressScale(source, 0.96f)
            .then(surfaceModifier)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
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
