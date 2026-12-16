package com.assetboard.ui.notes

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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Editorial doodle and artistic wordmark for the「笔记」tab header: pairs a hand-sketched
 * dog-eared notebook & bookmark doodle on soft watercolor splashes with gradient serif
 * lettering, a subtle highlighter wash, wavy ink underline flourish, and a brass sparkle.
 */
@Composable
internal fun NotesArtTitle(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f

    val wordBrush = remember(dark) {
        if (dark) {
            Brush.linearGradient(listOf(Color(0xFFF6FBF9), Color(0xFFA2E0CC)))
        } else {
            Brush.linearGradient(listOf(Color(0xFF0E1D19), Color(0xFF1B5E4E), Color(0xFF2D6C7A)))
        }
    }
    val washMint = cs.primary.copy(alpha = if (dark) 0.22f else 0.14f)
    val washBrass = cs.secondary.copy(alpha = if (dark) 0.24f else 0.18f)
    val flourishStart = cs.primary
    val flourishEnd = cs.secondary
    val sparkColor = if (dark) Color(0xFFF0CF85) else cs.secondary

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        NotesDoodleIcon(dark = dark, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(7.dp))
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = "笔记",
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Black,
                    fontSize = 27.sp,
                    letterSpacing = 1.8.sp,
                    brush = wordBrush,
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .padding(bottom = 3.dp)
                    .semantics { heading() }
                    .drawBehind {
                        val w = size.width
                        val h = size.height
                        // Soft stationery highlighter wash behind the baseline.
                        val washTop = h * 0.54f
                        val washBot = h * 0.88f
                        val washPath = Path().apply {
                            moveTo(-2.dp.toPx(), washBot - 1.dp.toPx())
                            cubicTo(w * 0.30f, washTop, w * 0.70f, washTop - 1.dp.toPx(), w + 3.dp.toPx(), washTop + 2.dp.toPx())
                            quadraticTo(w + 4.dp.toPx(), washBot, w * 0.94f, washBot + 0.5.dp.toPx())
                            cubicTo(w * 0.62f, washBot + 2.dp.toPx(), w * 0.26f, washBot + 1.dp.toPx(), -1.5.dp.toPx(), washBot + 1.5.dp.toPx())
                            close()
                        }
                        drawPath(
                            path = washPath,
                            brush = Brush.horizontalGradient(
                                0f to washMint,
                                0.58f to washBrass,
                                1f to Color.Transparent,
                                startX = 0f,
                                endX = w + 4.dp.toPx(),
                            ),
                        )

                        // Hand-drawn wavy ink underline flourish beneath「笔记」.
                        val waveY = h - 0.6.dp.toPx()
                        val wave = Path().apply {
                            moveTo(0.5.dp.toPx(), waveY)
                            cubicTo(
                                w * 0.30f,
                                waveY - 2.6.dp.toPx(),
                                w * 0.62f,
                                waveY + 1.8.dp.toPx(),
                                w + 2.dp.toPx(),
                                waveY - 1.6.dp.toPx(),
                            )
                        }
                        drawPath(
                            path = wave,
                            brush = Brush.horizontalGradient(
                                0f to flourishStart.copy(alpha = 0.74f),
                                0.68f to flourishEnd.copy(alpha = 0.84f),
                                1f to flourishEnd.copy(alpha = 0.30f),
                                startX = 0f,
                                endX = w + 2.dp.toPx(),
                            ),
                            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                        )
                    },
            )
            Canvas(Modifier.padding(start = 2.dp, top = 3.dp).size(7.dp)) {
                drawNoteSparkle(
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = 2.7.dp.toPx(),
                    color = sparkColor,
                )
            }
        }
    }
}

/** Playful hand-drawn watercolor doodle for Notes: dog-eared note page, bookmark ribbon, ink lines, and sparkle. */
@Composable
private fun NotesDoodleIcon(dark: Boolean, modifier: Modifier = Modifier) {
    val ink = if (dark) Color(0xFFEAF6F2) else Color(0xFF152924)
    val mint = if (dark) Color(0xFF7ADDC0) else Color(0xFF28856E)
    val brass = if (dark) Color(0xFFF0CF85) else Color(0xFFD6932C)
    val sky = if (dark) Color(0xFF7BC4FA) else Color(0xFF3E8EE0)

    Canvas(modifier) {
        val w = size.width
        val h = size.height

        // 1. Soft pastel watercolor splashes behind the hand-drawn notebook card.
        drawCircle(mint.copy(alpha = if (dark) 0.24f else 0.18f), w * 0.34f, Offset(w * 0.42f, h * 0.56f))
        drawCircle(brass.copy(alpha = if (dark) 0.22f else 0.19f), w * 0.23f, Offset(w * 0.70f, h * 0.30f))
        drawCircle(sky.copy(alpha = if (dark) 0.16f else 0.12f), w * 0.18f, Offset(w * 0.26f, h * 0.30f))

        val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

        // 2. Small warm bookmark ribbon peeking from the top edge of the note page.
        val bookmark = Path().apply {
            moveTo(w * 0.54f, h * 0.24f)
            lineTo(w * 0.54f, h * 0.12f)
            quadraticTo(w * 0.61f, h * 0.10f, w * 0.68f, h * 0.12f)
            lineTo(w * 0.68f, h * 0.24f)
            close()
        }
        drawPath(bookmark, color = brass.copy(alpha = if (dark) 0.45f else 0.36f))
        drawPath(bookmark, color = brass, style = Stroke(width = 1.35.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        // 3. Hand-sketched slightly organic dog-eared note card.
        val page = Path().apply {
            moveTo(w * 0.24f, h * 0.23f)
            quadraticTo(w * 0.49f, h * 0.21f, w * 0.72f, h * 0.23f)
            quadraticTo(w * 0.78f, h * 0.24f, w * 0.77f, h * 0.31f)
            quadraticTo(w * 0.78f, h * 0.48f, w * 0.76f, h * 0.64f)
            lineTo(w * 0.57f, h * 0.84f)
            quadraticTo(w * 0.39f, h * 0.85f, w * 0.24f, h * 0.83f)
            quadraticTo(w * 0.18f, h * 0.82f, w * 0.18f, h * 0.75f)
            quadraticTo(w * 0.17f, h * 0.52f, w * 0.19f, h * 0.30f)
            quadraticTo(w * 0.19f, h * 0.24f, w * 0.24f, h * 0.23f)
            close()
        }
        drawPath(page, color = ink, style = stroke)

        // Folded corner dog-ear triangle.
        val ear = Path().apply {
            moveTo(w * 0.57f, h * 0.84f)
            quadraticTo(w * 0.57f, h * 0.72f, w * 0.59f, h * 0.66f)
            quadraticTo(w * 0.66f, h * 0.65f, w * 0.76f, h * 0.64f)
        }
        drawPath(
            path = Path().apply {
                addPath(ear)
                close()
            },
            color = brass.copy(alpha = if (dark) 0.28f else 0.22f),
        )
        drawPath(ear, color = ink.copy(alpha = 0.88f), style = Stroke(width = 1.45.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        // 4. Playful hand-drawn note text strokes inside the card.
        val lineStroke = Stroke(width = 1.65.dp.toPx(), cap = StrokeCap.Round)
        val line1 = Path().apply {
            moveTo(w * 0.30f, h * 0.42f)
            quadraticTo(w * 0.47f, h * 0.39f, w * 0.63f, h * 0.41f)
        }
        drawPath(line1, color = mint, style = lineStroke)

        val line2 = Path().apply {
            moveTo(w * 0.30f, h * 0.56f)
            quadraticTo(w * 0.42f, h * 0.55f, w * 0.54f, h * 0.56f)
        }
        drawPath(line2, color = mint.copy(alpha = 0.82f), style = lineStroke)

        // Little warm bullet dot and short line on bottom-left.
        drawCircle(brass, 1.3.dp.toPx(), Offset(w * 0.31f, h * 0.69f))
        drawLine(
            color = ink.copy(alpha = 0.62f),
            start = Offset(w * 0.39f, h * 0.69f),
            end = Offset(w * 0.49f, h * 0.685f),
            strokeWidth = 1.45.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // 5. Hand-drawn brass 4-point sparkle top-right + companion ink dot top-left.
        drawNoteSparkle(center = Offset(w * 0.84f, h * 0.22f), radius = w * 0.11f, color = brass)
        drawCircle(ink.copy(alpha = 0.72f), 1.2.dp.toPx(), Offset(w * 0.16f, h * 0.20f))
    }
}

private fun DrawScope.drawNoteSparkle(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color = color.copy(alpha = 0.34f))
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = (radius * 0.28f).coerceAtLeast(1.1f), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}
