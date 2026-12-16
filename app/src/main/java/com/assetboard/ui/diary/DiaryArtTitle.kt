package com.assetboard.ui.diary

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Hand-lettered calligraphy wordmark for「日记」paired with organic stationery doodles
 * (watercolor highlight wash, wavy ink underline, mini fountain-pen sketch and brass sparkles).
 * Drawn purely with Compose Canvas so proportions stay crisp and identical across all devices
 * and light/dark themes without shipping heavy external CJK display fonts.
 */
@Composable
internal fun DiaryArtTitle(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val inkStart = cs.onSurface
    val inkEnd = cs.primary
    val shadowInk = cs.secondary.copy(alpha = if (dark) 0.28f else 0.22f)
    val washPrimary = cs.primary.copy(alpha = if (dark) 0.22f else 0.14f)
    val washWarm = cs.secondary.copy(alpha = if (dark) 0.28f else 0.22f)
    val doodleBrass = cs.secondary
    val doodleGreen = cs.primary

    Canvas(
        modifier = modifier
            .size(width = 114.dp, height = 42.dp)
            .semantics {
                heading()
                contentDescription = "日记"
            },
    ) {
        val sx = size.width / 114f
        val sy = size.height / 42f
        val s = minOf(sx, sy)
        fun p(x: Float, y: Float) = Offset(x * sx, y * sy)

        // 1. Soft watercolor / highlighter brush swash behind the lettering.
        val washPath = Path().apply {
            moveTo(2.5f * sx, 26.5f * sy)
            cubicTo(24f * sx, 21.5f * sy, 56f * sx, 19.5f * sy, 81f * sx, 21.2f * sy)
            cubicTo(84.2f * sx, 21.6f * sy, 84.8f * sx, 26.8f * sy, 81.2f * sx, 29.0f * sy)
            cubicTo(55f * sx, 32.5f * sy, 23f * sx, 34.8f * sy, 4.5f * sx, 33.8f * sy)
            cubicTo(1.2f * sx, 33.3f * sy, 0.5f * sx, 28.4f * sy, 2.5f * sx, 26.5f * sy)
            close()
        }
        drawPath(
            path = washPath,
            brush = Brush.linearGradient(
                colors = listOf(washPrimary, washWarm, washPrimary.copy(alpha = washPrimary.alpha * 0.3f)),
                start = p(2f, 28f),
                end = p(84f, 24f),
            ),
        )
        // Warm glow dab behind the top-right sparkle doodle.
        drawCircle(
            color = washWarm.copy(alpha = washWarm.alpha * 0.65f),
            radius = 7.2f * s,
            center = p(98f, 11.5f),
        )

        // 2. Hand-lettered「日记」paths (calligraphic upward tilt, organic curve, flowing hook).
        val inkBrush = Brush.linearGradient(
            colors = listOf(inkStart, inkStart, inkEnd),
            start = p(10f, 8f),
            end = p(78f, 32f),
        )

        fun drawWordmark(dx: Float, dy: Float, brush: Brush?, solid: Color?) {
            fun x(v: Float) = (v + dx) * sx
            fun y(v: Float) = (v + dy) * sy
            fun stroke(width: Float, path: Path) {
                val style = Stroke(width = width * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                if (brush != null) drawPath(path, brush = brush, style = style)
                else if (solid != null) drawPath(path, color = solid, style = style)
            }

            // 「日」
            stroke(
                3.4f,
                Path().apply {
                    moveTo(x(13.8f), y(10.8f))
                    quadraticTo(x(12.6f), y(21.0f), x(13.4f), y(31.2f))
                },
            )
            stroke(
                3.4f,
                Path().apply {
                    moveTo(x(13.5f), y(11.6f))
                    quadraticTo(x(22.0f), y(9.6f), x(30.6f), y(8.8f))
                    quadraticTo(x(31.2f), y(19.0f), x(29.8f), y(30.8f))
                },
            )
            stroke(
                2.8f,
                Path().apply {
                    moveTo(x(15.6f), y(20.6f))
                    quadraticTo(x(21.8f), y(19.2f), x(27.5f), y(18.8f))
                },
            )
            stroke(
                3.2f,
                Path().apply {
                    moveTo(x(13.8f), y(30.4f))
                    quadraticTo(x(21.8f), y(29.3f), x(30.2f), y(28.8f))
                },
            )

            // 「记」— left radical 讠
            stroke(
                3.5f,
                Path().apply {
                    moveTo(x(46.2f), y(8.2f))
                    quadraticTo(x(48.8f), y(10.0f), x(50.8f), y(12.4f))
                },
            )
            stroke(
                3.1f,
                Path().apply {
                    moveTo(x(42.2f), y(19.0f))
                    quadraticTo(x(45.8f), y(18.0f), x(48.8f), y(17.2f))
                    quadraticTo(x(48.4f), y(24.0f), x(47.8f), y(30.2f))
                    quadraticTo(x(51.0f), y(28.4f), x(54.2f), y(25.6f))
                },
            )

            // 「记」— right radical 己
            stroke(
                3.2f,
                Path().apply {
                    moveTo(x(56.8f), y(11.2f))
                    quadraticTo(x(63.4f), y(9.8f), x(70.6f), y(9.1f))
                    quadraticTo(x(70.2f), y(14.0f), x(69.0f), y(18.6f))
                },
            )
            stroke(
                2.9f,
                Path().apply {
                    moveTo(x(57.4f), y(19.6f))
                    quadraticTo(x(63.2f), y(18.8f), x(69.2f), y(18.4f))
                },
            )
            stroke(
                3.3f,
                Path().apply {
                    moveTo(x(57.8f), y(19.4f))
                    quadraticTo(x(57.2f), y(26.0f), x(58.4f), y(28.8f))
                    quadraticTo(x(59.6f), y(31.2f), x(65.4f), y(31.0f))
                    quadraticTo(x(71.4f), y(30.8f), x(73.8f), y(29.8f))
                    quadraticTo(x(75.5f), y(28.8f), x(75.8f), y(24.8f))
                },
            )
        }

        // Offset warm brass shadow + main gradient ink.
        drawWordmark(1.25f, 1.25f, brush = null, solid = shadowInk)
        drawWordmark(0f, 0f, brush = inkBrush, solid = null)

        // 3. Hand-drawn wavy ink underline flourish beneath「日记」.
        val wave = Path().apply {
            moveTo(9.5f * sx, 37.2f * sy)
            cubicTo(22f * sx, 34.6f * sy, 34f * sx, 39.8f * sy, 48f * sx, 36.8f * sy)
            cubicTo(60f * sx, 34.4f * sy, 70f * sx, 38.0f * sy, 81f * sx, 34.6f * sy)
        }
        drawPath(
            path = wave,
            brush = Brush.linearGradient(listOf(doodleGreen.copy(alpha = 0.78f), doodleBrass.copy(alpha = 0.88f)), p(9f, 37f), p(81f, 35f)),
            style = Stroke(width = 1.9f * s, cap = StrokeCap.Round),
        )

        // 4. Mini hand-drawn fountain pen / pencil doodle tilted beside「记」.
        val penOutline = Stroke(width = 1.65f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val penColor = doodleGreen.copy(alpha = if (dark) 0.92f else 0.86f)
        // Pen body (organic capsule tilted from top-right to bottom-left nib).
        val penBody = Path().apply {
            moveTo(90.5f * sx, 28.4f * sy)
            lineTo(100.8f * sx, 18.2f * sy)
            quadraticTo(103.2f * sx, 16.0f * sy, 105.4f * sx, 18.2f * sy)
            quadraticTo(107.4f * sx, 20.2f * sy, 105.2f * sx, 22.6f * sy)
            lineTo(94.8f * sx, 32.8f * sy)
            close()
        }
        drawPath(penBody, color = doodleBrass.copy(alpha = if (dark) 0.22f else 0.16f))
        drawPath(penBody, color = penColor, style = penOutline)
        // Pen collar band.
        drawLine(doodleBrass, p(98.5f, 20.5f), p(102.9f, 24.9f), strokeWidth = 1.5f * s, cap = StrokeCap.Round)
        // Pointed nib tip.
        val nib = Path().apply {
            moveTo(90.5f * sx, 28.4f * sy)
            lineTo(87.2f * sx, 34.4f * sy)
            lineTo(94.8f * sx, 32.8f * sy)
        }
        drawPath(nib, color = penColor, style = penOutline)
        // Tiny flowing ink dots off the nib tip.
        drawCircle(doodleBrass.copy(alpha = 0.85f), radius = 1.1f * s, center = p(84.4f, 34.4f))

        // 5. Hand-drawn brass 4-point sparkle stars.
        drawSparkle(center = p(98.2f, 10.6f), radius = 4.9f * s, color = doodleBrass)
        drawSparkle(center = p(84.8f, 9.2f), radius = 2.7f * s, color = doodleGreen.copy(alpha = 0.72f))
        drawCircle(doodleBrass.copy(alpha = 0.65f), radius = 1.15f * s, center = p(109.2f, 15.0f))
    }
}

private fun DrawScope.drawSparkle(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color = color.copy(alpha = 0.26f))
    drawPath(path, color = color, style = Stroke(width = (radius * 0.26f).coerceAtLeast(1.2f), cap = StrokeCap.Round, join = StrokeJoin.Round))
}
