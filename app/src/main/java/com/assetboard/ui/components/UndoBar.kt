package com.assetboard.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** A short message, optionally with an undo (or another [action]) offered for [UNDO_MS]. */
data class UndoEvent(val text: String, val action: String = "撤销", val undo: (suspend () -> Unit)? = null)

/**
 * Long enough to reach the button, short enough not to hang over the list. It must outlast the
 * dust ([DUST_SECONDS] plus the hold), which it does by far: an undo before the dust settles shows
 * the row at once anyway (see [DustState.register]).
 */
const val UNDO_MS = 3_000L
/** How long a plain message stays. */
const val MESSAGE_MS = 2_500L

/** Snackbar content that knows how long its action stays, for the countdown ring. */
class TimedVisuals(
    override val message: String,
    override val actionLabel: String?,
    val millis: Long,
) : SnackbarVisuals {
    override val withDismissAction = false
    override val duration = SnackbarDuration.Indefinite
}

/**
 * Shows [events] one at a time; a newer one replaces the one on screen. Undo stays offered for
 * [UNDO_MS], plain messages a little less.
 */
@Composable
fun UndoMessages(events: Flow<UndoEvent>, host: SnackbarHostState, onUndo: (UndoEvent) -> Unit) {
    val accessibilityManager = LocalAccessibilityManager.current
    val undo by rememberUpdatedState(onUndo)
    LaunchedEffect(events, host, accessibilityManager) {
        events.collectLatest { e ->
            val hasAction = e.undo != null
            val baseMillis = if (hasAction) UNDO_MS else MESSAGE_MS
            val millis = accessibilityManager?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = baseMillis,
                containsIcons = true,
                containsText = true,
                containsControls = hasAction,
            ) ?: baseMillis
            val result = withTimeoutOrNull(millis) {
                host.showSnackbar(TimedVisuals(e.text, if (hasAction) e.action else null, millis))
            }
            if (result == null) host.currentSnackbarData?.dismiss()
            if (result == SnackbarResult.ActionPerformed) undo(e)
        }
    }
}

/**
 * The app's snackbars as a small frosted capsule rather than a full-width bar, so the list stays
 * readable under it. Swipe it sideways to dismiss.
 */
@Composable
fun GlassSnackbarHost(host: SnackbarHostState, modifier: Modifier = Modifier, backdrop: Backdrop? = null) {
    SnackbarHost(host, modifier) { data -> GlassSnackbar(data, backdrop) }
}

@Composable
private fun GlassSnackbar(data: SnackbarData, backdrop: Backdrop?) {
    val cs = MaterialTheme.colorScheme
    val style = glass
    val shape = RoundedCornerShape(50)
    val visuals = data.visuals
    val action = visuals.actionLabel
    val showDismiss = action == null && visuals.withDismissAction
    val millis = (visuals as? TimedVisuals)?.millis
    val reducedMotion = rememberReducedMotion()
    val showRing = millis != null && millis in 1L..60_000L && !reducedMotion
    val left = remember(data) { Animatable(1f) }
    LaunchedEffect(data, showRing) {
        if (showRing && millis != null) {
            left.animateTo(0f, tween(millis.toInt(), easing = LinearEasing))
        }
    }
    val dx = remember(data) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val dismissAt = with(LocalDensity.current) { 72.dp.toPx() }
    Box(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        Row(
            Modifier
                .graphicsLayer {
                    translationX = dx.value
                    alpha = 1f - (abs(dx.value) / (dismissAt * 2)).coerceAtMost(0.8f)
                }
                .pointerInput(data) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (abs(dx.value) > dismissAt) data.dismiss()
                            else scope.launch { dx.animateTo(0f, Motion.soft()) }
                        },
                        onDragCancel = { scope.launch { dx.animateTo(0f, Motion.soft()) } },
                    ) { change, amount ->
                        change.consume()
                        scope.launch { dx.snapTo(dx.value + amount) }
                    }
                }
                .widthIn(max = 380.dp)
                .heightIn(min = 48.dp)
                .frosted(backdrop, shape, style, elevation = 12.dp)
                .padding(start = 18.dp, end = if (action != null || showDismiss) 4.dp else 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                visuals.message,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(vertical = 12.dp),
            )
            if (action != null) {
                Spacer(Modifier.width(6.dp))
                val actionSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 48.dp)
                        .clickable(
                            interactionSource = actionSource,
                            indication = null,
                            role = Role.Button,
                            onClick = { data.performAction() },
                        )
                        .padding(horizontal = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier
                            .height(34.dp)
                            .pressScale(actionSource, 0.95f)
                            .clip(RoundedCornerShape(50))
                            .background(cs.primary.copy(alpha = 0.10f))
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showRing) {
                            val ring = cs.primary
                            val track = cs.primary.copy(alpha = 0.16f)
                            Canvas(Modifier.size(15.dp)) {
                                val w = 2.dp.toPx()
                                val s = Size(size.width - w, size.height - w)
                                val o = Offset(w / 2, w / 2)
                                drawArc(track, 0f, 360f, false, o, s, style = Stroke(w))
                                drawArc(ring, -90f, 360f * left.value, false, o, s, style = Stroke(w, cap = StrokeCap.Round))
                            }
                            Spacer(Modifier.width(7.dp))
                        }
                        Text(action, style = MaterialTheme.typography.labelLarge, color = cs.primary)
                    }
                }
            } else if (showDismiss) {
                Spacer(Modifier.width(4.dp))
                val closeSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .size(48.dp)
                        .clickable(
                            interactionSource = closeSource,
                            indication = null,
                            role = Role.Button,
                            onClick = { data.dismiss() },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .pressScale(closeSource, 0.92f)
                            .clip(RoundedCornerShape(50))
                            .background(cs.onSurface.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "关闭提示",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}
