package com.assetboard.ui.assistant

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Editorial doodle and artistic wordmark for the「日盈 AI」tab header, echoing Gain's
 * Pine & Warm Gold ("松烟鎏金") palette and matching the handcrafted header family shared
 * across Assets, Todo, Diary, and Notes. Sized compactly so all five header actions stay
 * on a single row on standard phones and still wrap cleanly via [TabHeader] on narrow screens.
 */
@Composable
internal fun AssistantArtTitle(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val pal = assistantPalette
    val dark = cs.background.luminance() < 0.5f

    val gainBrush = remember(dark) {
        if (dark) {
            Brush.linearGradient(listOf(Color(0xFFF4FAF7), Color(0xFFA2E2CE)))
        } else {
            Brush.linearGradient(listOf(Color(0xFF10241E), Color(0xFF155042), Color(0xFF216B5A)))
        }
    }
    val aiBrush = remember(dark) {
        if (dark) {
            Brush.linearGradient(listOf(Color(0xFFF2CD7E), Color(0xFFA6AEFF)))
        } else {
            Brush.linearGradient(listOf(Color(0xFFB87A1E), Color(0xFF535BB0)))
        }
    }
    val washGold = pal.brandGold.copy(alpha = if (dark) 0.22f else 0.17f)
    val washPine = pal.brandEmerald.copy(alpha = if (dark) 0.20f else 0.12f)
    val flourishStart = if (dark) Color(0xFF7ADDC0) else pal.brandEmerald
    val flourishEnd = if (dark) Color(0xFFF2CD7E) else pal.brandGold
    val sparkColor = if (dark) Color(0xFFF2CD7E) else pal.brandGold

    val wordmark = remember(gainBrush, aiBrush) {
        buildAnnotatedString {
            withStyle(
                SpanStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Black,
                    fontSize = 22.sp,
                    letterSpacing = 0.6.sp,
                    brush = gainBrush,
                ),
            ) {
                append("日盈")
            }
            withStyle(SpanStyle(fontSize = 18.sp)) {
                append(" ")
            }
            withStyle(
                SpanStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    fontSize = 21.sp,
                    letterSpacing = 0.3.sp,
                    brush = aiBrush,
                ),
            ) {
                append("AI")
            }
        }
    }

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        AssistantDoodleIcon(dark = dark, modifier = Modifier.size(27.dp))
        Spacer(Modifier.width(5.dp))
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = wordmark,
                style = TextStyle(fontFamily = FontFamily.Serif, fontSize = 22.sp),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .padding(bottom = 3.dp)
                    .semantics { heading() }
                    .drawBehind {
                        val w = size.width
                        val h = size.height
                        // Soft watercolor highlighter swash tucked behind the lower lettering.
                        val washTop = h * 0.50f
                        val washBot = h * 0.86f
                        val washPath = Path().apply {
                            moveTo(-2.dp.toPx(), washBot - 1.dp.toPx())
                            cubicTo(w * 0.28f, washTop, w * 0.68f, washTop - 1.dp.toPx(), w + 2.dp.toPx(), washTop + 2.dp.toPx())
                            quadraticTo(w + 3.dp.toPx(), washBot, w * 0.94f, washBot + 0.5.dp.toPx())
                            cubicTo(w * 0.60f, washBot + 2.dp.toPx(), w * 0.24f, washBot + 1.dp.toPx(), -1.dp.toPx(), washBot + 1.5.dp.toPx())
                            close()
                        }
                        drawPath(
                            path = washPath,
                            brush = Brush.horizontalGradient(
                                0f to washPine,
                                0.58f to washGold,
                                1f to washGold.copy(alpha = washGold.alpha * 0.25f),
                                startX = 0f,
                                endX = w + 3.dp.toPx(),
                            ),
                        )

                        // Playful hand-drawn arched brush underline flourish beneath the wordmark.
                        val waveY = h - 0.8.dp.toPx()
                        val wave = Path().apply {
                            moveTo(1.dp.toPx(), waveY)
                            cubicTo(
                                w * 0.34f,
                                waveY - 2.6.dp.toPx(),
                                w * 0.66f,
                                waveY + 1.2.dp.toPx(),
                                w + 1.dp.toPx(),
                                waveY - 1.8.dp.toPx(),
                            )
                        }
                        drawPath(
                            path = wave,
                            brush = Brush.horizontalGradient(
                                0f to flourishStart.copy(alpha = 0.72f),
                                0.62f to flourishEnd.copy(alpha = 0.86f),
                                1f to flourishEnd.copy(alpha = 0.35f),
                                startX = 0f,
                                endX = w + 1.dp.toPx(),
                            ),
                            style = Stroke(width = 1.65.dp.toPx(), cap = StrokeCap.Round),
                        )
                    },
            )
            Canvas(Modifier.padding(start = 1.dp, top = 2.dp).size(6.dp)) {
                drawSpark(
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = 2.4.dp.toPx(),
                    color = sparkColor,
                    fillAlpha = 0.45f,
                )
            }
        }
    }
}

/** Playful hand-drawn watercolor doodle for AI: pastel splashes, tilted star-orbit ring, and twin sparks. */
@Composable
private fun AssistantDoodleIcon(dark: Boolean, modifier: Modifier = Modifier) {
    val ink = if (dark) Color(0xFFEAF6F2) else Color(0xFF152924)
    val mint = if (dark) Color(0xFF7ADDC0) else Color(0xFF1F7A63)
    val gold = if (dark) Color(0xFFF2CD7E) else Color(0xFFC98B28)
    val indigo = if (dark) Color(0xFFA6AEFF) else Color(0xFF535BB0)

    Canvas(modifier) {
        val w = size.width
        val h = size.height

        // 1. Soft watercolor pastel splashes behind the sketch.
        drawCircle(gold.copy(alpha = if (dark) 0.24f else 0.20f), w * 0.33f, Offset(w * 0.46f, h * 0.54f))
        drawCircle(mint.copy(alpha = if (dark) 0.22f else 0.16f), w * 0.24f, Offset(w * 0.30f, h * 0.66f))
        drawCircle(indigo.copy(alpha = if (dark) 0.22f else 0.15f), w * 0.22f, Offset(w * 0.72f, h * 0.30f))

        // 2. Hand-sketched tilted orbital loop wrapping around the central star.
        val orbitStroke = Stroke(width = 1.55.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val backArc = Path().apply {
            moveTo(w * 0.14f, h * 0.62f)
            cubicTo(w * 0.08f, h * 0.42f, w * 0.32f, h * 0.20f, w * 0.64f, h * 0.21f)
            cubicTo(w * 0.80f, h * 0.22f, w * 0.88f, h * 0.30f, w * 0.85f, h * 0.41f)
        }
        drawPath(backArc, color = ink.copy(alpha = 0.86f), style = orbitStroke)

        val frontArc = Path().apply {
            moveTo(w * 0.84f, h * 0.48f)
            cubicTo(w * 0.80f, h * 0.67f, w * 0.54f, h * 0.84f, w * 0.28f, h * 0.81f)
            cubicTo(w * 0.18f, h * 0.80f, w * 0.13f, h * 0.74f, w * 0.14f, h * 0.66f)
        }
        drawPath(frontArc, color = mint, style = orbitStroke)

        // 3. Central hand-drawn radiant 4-point star spark.
        drawSpark(
            center = Offset(w * 0.49f, h * 0.51f),
            radius = w * 0.25f,
            color = gold,
            outlineColor = ink,
            fillAlpha = if (dark) 0.42f else 0.34f,
            strokeWidth = 1.45.dp.toPx(),
        )

        // 4. Companion mini indigo star and ink dots for playful depth.
        drawSpark(
            center = Offset(w * 0.81f, h * 0.20f),
            radius = w * 0.11f,
            color = indigo,
            fillAlpha = 0.50f,
            strokeWidth = 1.1.dp.toPx(),
        )
        drawCircle(ink.copy(alpha = 0.72f), 1.15.dp.toPx(), Offset(w * 0.19f, h * 0.24f))
        drawCircle(gold.copy(alpha = 0.85f), 1.1.dp.toPx(), Offset(w * 0.77f, h * 0.79f))
    }
}

private fun DrawScope.drawSpark(
    center: Offset,
    radius: Float,
    color: Color,
    outlineColor: Color = color,
    fillAlpha: Float = 0.30f,
    strokeWidth: Float = (radius * 0.28f).coerceAtLeast(1.1f),
) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color = color.copy(alpha = fillAlpha))
    drawPath(
        path = path,
        color = outlineColor,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}
