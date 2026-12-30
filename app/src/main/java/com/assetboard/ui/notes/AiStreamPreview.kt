package com.assetboard.ui.notes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.assetboard.domain.notes.NoteMarkdown
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Inline Liquid Glass AI streaming preview card for Diary & Notes:
 * expands and collapses with a critically damped spring so editors never jump 200dp on start/stop,
 * keeps a fixed-width dual-tone badge slot so the title never shifts when the first token arrives,
 * uses tabular numerals for live character counts, and renders a softly breathing streaming caret.
 */
@Composable
fun AiStreamPreview(
    busy: Boolean,
    text: String,
    status: String = "正在整理文字…",
    onCancel: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // Retain the last visible snapshot while the exit spring collapses so content doesn't flash empty.
    var latchedText by remember { mutableStateOf(text) }
    var latchedStatus by remember { mutableStateOf(status) }
    if (busy) {
        latchedText = text
        latchedStatus = status
    }
    val shownText = if (busy) text else latchedText
    val shownStatus = if (busy) status else latchedStatus

    AnimatedVisibility(
        visible = busy,
        modifier = modifier.fillMaxWidth(),
        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
    ) {
        val cs = MaterialTheme.colorScheme
        val dark = cs.background.luminance() < 0.5f
        val reducedMotion = rememberReducedMotion()
        val aiAccent = if (dark) Color(0xFF96A4FF) else Color(0xFF535BB0)
        val cardShape = RoundedCornerShape(20.dp)
        val scroll = rememberScrollState()

        val pulse: Float
        val caretAlpha: Float
        if (!reducedMotion && busy) {
            val infinite = rememberInfiniteTransition(label = "aiStreamPulse")
            pulse = infinite.animateFloat(
                initialValue = 0.90f,
                targetValue = 1.08f,
                animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
                label = "badgePulse",
            ).value
            caretAlpha = infinite.animateFloat(
                initialValue = 0.28f,
                targetValue = 0.95f,
                animationSpec = infiniteRepeatable(tween(560), RepeatMode.Reverse),
                label = "caretBlink",
            ).value
        } else {
            pulse = 1f
            caretAlpha = 0.85f
        }

        val rendered = remember(shownText, cs) {
            NoteBodyLook(
                doc = NoteMarkdown.parse(shownText),
                activeLines = null,
                bodySize = 16.sp,
                titleSize = 20.sp,
                textColor = cs.onSurface,
                mutedColor = cs.onSurfaceVariant,
                faintColor = cs.outline,
                accent = cs.primary,
                codeBackground = cs.surfaceContainerHighest,
                promoteTitle = false,
            ).filter(AnnotatedString(shownText)).text
        }

        val previewWithCaret = remember(rendered, cs.primary, caretAlpha) {
            buildAnnotatedString {
                append(rendered)
                withStyle(SpanStyle(color = cs.primary.copy(alpha = caretAlpha))) {
                    append(" ▍")
                }
            }
        }

        // Follow the measured content height smoothly as tokens stream in.
        LaunchedEffect(scroll) {
            snapshotFlow { scroll.maxValue }.distinctUntilChanged().collect { max ->
                if (max > 0) scroll.scrollTo(max)
            }
        }

        val charCount = remember(shownText) { shownText.count { !it.isWhitespace() } }
        val borderBrush = remember(cs.primary, aiAccent, dark) {
            Brush.linearGradient(
                listOf(
                    cs.primary.copy(alpha = if (dark) 0.42f else 0.28f),
                    aiAccent.copy(alpha = if (dark) 0.36f else 0.24f),
                    cs.outlineVariant.copy(alpha = if (dark) 0.28f else 0.36f),
                ),
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .then(if (busy) Modifier.testTag("ai-stream-preview") else Modifier)
                .glass(
                    shape = cardShape,
                    style = glass,
                    tint = cs.primary.copy(alpha = if (dark) 0.08f else 0.045f),
                )
                .clip(cardShape)
                .drawBehind {
                    if (size.width > 0f && size.height > 0f) {
                        drawRect(
                            Brush.verticalGradient(
                                0f to aiAccent.copy(alpha = if (dark) 0.14f else 0.075f),
                                0.55f to Color.Transparent,
                            ),
                        )
                        val glowCenter = Offset(size.width * 0.14f, 0f)
                        val glowRadius = size.width * 0.62f
                        drawCircle(
                            Brush.radialGradient(
                                listOf(cs.primary.copy(alpha = if (dark) 0.16f else 0.09f), Color.Transparent),
                                center = glowCenter,
                                radius = glowRadius,
                            ),
                            radius = glowRadius,
                            center = glowCenter,
                        )
                    }
                }
                .border(0.75.dp, borderBrush, cardShape)
                .padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = if (shownText.isNotEmpty()) 12.dp else 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Fixed 30dp badge slot prevents the status label from jumping left when streaming starts.
                val badgeShape = RoundedCornerShape(10.dp)
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(badgeShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    cs.primary.copy(alpha = if (dark) 0.24f else 0.14f),
                                    aiAccent.copy(alpha = if (dark) 0.20f else 0.11f),
                                ),
                            ),
                        )
                        .border(0.65.dp, cs.primary.copy(alpha = if (dark) 0.36f else 0.22f), badgeShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (shownText.isEmpty() && busy) {
                        CircularProgressIndicator(
                            Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = cs.primary,
                        )
                    } else {
                        Icon(
                            Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer {
                                    scaleX = pulse
                                    scaleY = pulse
                                },
                        )
                    }
                }

                Text(
                    text = if (shownText.isEmpty()) shownStatus else "正在生成 · $charCount 字",
                    style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                val stopSource = remember { MutableInteractionSource() }
                val pillShape = RoundedCornerShape(50)
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(pillShape)
                        .clickable(
                            interactionSource = stopSource,
                            indication = LocalIndication.current,
                            enabled = busy,
                            role = Role.Button,
                            onClick = onCancel,
                        )
                        .padding(horizontal = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier
                            .pressScale(stopSource, 0.94f)
                            .clip(pillShape)
                            .background(cs.error.copy(alpha = if (dark) 0.18f else 0.10f))
                            .border(0.65.dp, cs.error.copy(alpha = if (dark) 0.38f else 0.24f), pillShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Outlined.StopCircle,
                            contentDescription = null,
                            tint = cs.error,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            "停止",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.error,
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = shownText.isNotEmpty(),
                enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                exit = shrinkVertically(Motion.soft()) + fadeOut(tween(100)),
            ) {
                val wellShape = RoundedCornerShape(14.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(wellShape)
                        .background(cs.onSurface.copy(alpha = if (dark) 0.055f else 0.028f))
                        .border(0.5.dp, cs.outlineVariant.copy(alpha = if (dark) 0.32f else 0.42f), wellShape)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = previewWithCaret,
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 184.dp)
                            .verticalScrollWithIndicator(scroll),
                    )
                }
            }
        }
    }
}
