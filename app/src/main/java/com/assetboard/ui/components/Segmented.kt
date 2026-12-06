package com.assetboard.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

enum class SegmentStyle {
    /** A light track with a raised card-coloured thumb: the default choice between views. */
    SOFT,
    /** The thumb in the theme colour: the one control a page is about. */
    SOLID,
    /** No track, a faintly tinted thumb: a secondary choice that should not compete. */
    TINT,
}

/**
 * One choice out of a few, as a pill whose thumb slides to the picked option on a spring. The
 * labels take the picked colour exactly where the thumb covers them, so the colour moves with it
 * rather than switching at the end; every label keeps one weight so nothing shifts sideways, and a
 * pick gives a light tick.
 */
@Composable
fun <T> SegmentedControl(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    style: SegmentStyle = SegmentStyle.SOFT,
    height: Dp = 36.dp,
    /** The labels' type; a smaller one for a control sharing a row with its name. */
    textStyle: TextStyle = MaterialTheme.typography.labelLarge,
) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val index = options.indexOf(selected).coerceAtLeast(0)
    val pos by animateFloatAsState(
        index.toFloat(),
        spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessMedium),
        label = "thumb",
    )
    // On glass the track is a subtle quiet well and the soft thumb a crisp raised capsule.
    val onGlass = LocalAmbient.current != null
    val dark = cs.background.luminance() < 0.5f
    val track = when {
        style == SegmentStyle.TINT -> Color.Transparent
        onGlass -> if (dark) Color.White.copy(alpha = 0.08f) else cs.onSurface.copy(alpha = 0.055f)
        style == SegmentStyle.SOFT -> cs.surfaceContainerHigh
        else -> cs.surfaceContainer
    }
    val thumb = when (style) {
        SegmentStyle.SOFT -> if (onGlass) (if (dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.94f)) else cs.surfaceContainerLowest
        SegmentStyle.SOLID -> cs.primary
        SegmentStyle.TINT -> cs.primary.copy(alpha = 0.12f)
    }
    val thumbBorder = when (style) {
        SegmentStyle.SOFT -> if (dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.92f)
        SegmentStyle.SOLID -> Color.White.copy(alpha = 0.22f)
        SegmentStyle.TINT -> Color.Transparent
    }
    val on = if (style == SegmentStyle.SOLID) cs.onPrimary else cs.primary
    val off = cs.onSurfaceVariant
    val inset = if (style == SegmentStyle.TINT) 0.dp else 3.dp
    // Keep at least a 48dp touch envelope while allowing the visible pill track to stay refined.
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(height + inset * 2)
                .clip(RoundedCornerShape(50))
                .background(track)
                .padding(inset),
        ) {
            val w = maxWidth / options.size.coerceAtLeast(1)
            Box(
                Modifier
                    .offset { IntOffset((w.toPx() * pos).roundToInt(), 0) }
                    .width(w)
                    .fillMaxHeight()
                    .then(
                        when (style) {
                            SegmentStyle.SOFT -> Modifier.shadow(2.dp, RoundedCornerShape(50), ambientColor = Color.Black.copy(alpha = 0.07f), spotColor = Color.Black.copy(alpha = 0.11f))
                            // The solid thumb casts a little of its own colour, so it reads as lit rather than flat.
                            SegmentStyle.SOLID -> Modifier.shadow(5.dp, RoundedCornerShape(50), ambientColor = cs.primary.copy(alpha = 0.35f), spotColor = cs.primary.copy(alpha = 0.45f))
                            SegmentStyle.TINT -> Modifier
                        },
                    )
                    .clip(RoundedCornerShape(50))
                    .background(if (style == SegmentStyle.SOLID) Brush.verticalGradient(listOf(cs.primary.copy(alpha = 0.92f), cs.primary)) else SolidColor(thumb))
                    .then(if (thumbBorder != Color.Transparent) Modifier.border(0.6.dp, thumbBorder, RoundedCornerShape(50)) else Modifier),
            )
            // Labels twice: the unpicked colour outside the thumb, the picked colour inside it, each
            // clipped to the thumb's live bounds, so text stays crisp wherever the thumb is mid-slide.
            Labels(options, label, off, textStyle, Modifier.drawWithContent {
                val l = w.toPx() * pos
                clipRect(l, 0f, l + w.toPx(), size.height, ClipOp.Difference) { this@drawWithContent.drawContent() }
            })
            Labels(options, label, on, textStyle, Modifier.drawWithContent {
                val l = w.toPx() * pos
                clipRect(l, 0f, l + w.toPx(), size.height) { this@drawWithContent.drawContent() }
            })
        }
        Row(Modifier.matchParentSize()) {
            options.forEach { o ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            if (o != selected) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(o)
                            }
                        }
                        // The labels below are drawn twice; this is the one screen readers and tests see.
                        .semantics {
                            role = Role.Tab
                            this.selected = o == selected
                            text = AnnotatedString(label(o))
                        },
                )
            }
        }
    }
}

@Composable
private fun <T> Labels(options: List<T>, label: (T) -> String, color: Color, textStyle: TextStyle, modifier: Modifier) {
    Row(modifier.fillMaxSize().clearAndSetSemantics {}) {
        options.forEach { o ->
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Text(
                    label(o),
                    color = color,
                    style = textStyle,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
        }
    }
}
