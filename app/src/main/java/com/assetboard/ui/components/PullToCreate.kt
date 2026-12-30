package com.assetboard.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Pulling a list down past its top makes something new: the list follows the finger at half
 * speed, a hint appears in the space it leaves, and letting go past [threshold] calls [onCreate].
 * Scrolling back up first takes the pull back. While not [enabled] (what it would make is already
 * open, or the list is busy) the list just stops at its top.
 */
@Stable
class PullToCreate internal constructor(
    private val threshold: Float,
    private val haptic: HapticFeedback,
    private val scope: CoroutineScope,
) : NestedScrollConnection {
    var pulled by mutableFloatStateOf(0f)
        private set
    internal var onCreate: () -> Unit = {}
    internal var enabled: () -> Boolean = { true }
    internal var reducedMotion: Boolean = false
    val armed: Boolean get() = pulled >= threshold
    val progress: Float get() = (pulled / threshold).coerceIn(0f, 1f)

    private fun pullBy(dy: Float) {
        val was = armed
        pulled = (pulled + dy).coerceAtLeast(0f)
        if (armed != was) haptic.performHapticFeedback(if (armed) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.SegmentTick)
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available.y < 0 && pulled > 0f) {
            val used = maxOf(available.y, -pulled)
            pullBy(used)
            return Offset(0f, used)
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // Only a finger pulls; a fling that reaches the top just stops there.
        if (source == NestedScrollSource.UserInput && available.y > 0f && enabled()) {
            pullBy(available.y * 0.5f)
            return Offset(0f, available.y)
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (pulled <= 0f) return Velocity.Zero
        if (armed && enabled()) onCreate()
        if (reducedMotion) {
            pulled = 0f
        } else {
            scope.launch {
                animate(
                    pulled,
                    0f,
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
                ) { v, _ -> pulled = v.coerceAtLeast(0f) }
            }
        }
        return available
    }
}

@Composable
fun rememberPullToCreate(enabled: Boolean = true, onCreate: () -> Unit): PullToCreate {
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()
    val state = remember { PullToCreate(threshold, haptic, scope) }
    val create by rememberUpdatedState(onCreate)
    val on by rememberUpdatedState(enabled)
    state.onCreate = { create() }
    state.enabled = { on }
    state.reducedMotion = reducedMotion
    return state
}

/**
 * Translates drawn list content on a GPU [androidx.compose.ui.graphics.layer.GraphicsLayer]
 * only while pulled (`pulled > 0.5f`), avoiding 120Hz LazyColumn re-measurement and pointer
 * coordinate feedback jitter.
 */
fun Modifier.pullTranslation(state: PullToCreate): Modifier = composed {
    val layer = rememberGraphicsLayer()
    drawWithContent {
        val dy = state.pulled
        if (dy > 0.5f) {
            layer.translationY = dy
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        } else {
            drawContent()
        }
    }
}

/**
 * The list ([content]) with the pull gesture and [hint] in the space the pull opens above it,
 * saying what letting go will do. Drawn content translates smoothly on the GPU without re-measuring
 * the underlying list on every frame.
 */
@Composable
fun PullToCreateBox(
    state: PullToCreate,
    hint: String,
    armedHint: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Edit,
    translateContent: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.nestedScroll(state)) {
        if (translateContent) {
            Box(Modifier.pullTranslation(state), content = content)
        } else {
            content()
        }
        PullHint(state, hint, armedHint, icon, Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun PullHint(
    state: PullToCreate,
    hint: String,
    armedHint: String,
    icon: ImageVector,
    modifier: Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val pillShape = RoundedCornerShape(50)
    val spin by animateFloatAsState(
        if (state.armed) 1f else 0f,
        if (reducedMotion) snap() else Motion.snappy(),
        label = "armed",
    )
    val badgeTop = lerp(cs.primary, Color.White, if (dark) 0.14f else 0.18f)
    val badgeBottom = lerp(cs.primary, Color.Black, if (dark) 0.08f else 0.06f)
    Row(
        modifier
            .padding(top = 14.dp)
            .graphicsLayer {
                val p = state.progress
                alpha = p
                if (!reducedMotion) {
                    translationY = (state.pulled - 60.dp.toPx()).coerceAtMost(0f) * 0.4f
                    val s = 0.88f + 0.12f * p
                    scaleX = s
                    scaleY = s
                }
            }
            .frosted(LocalBackdrop.current, pillShape, glass, elevation = 10.dp)
            .clip(pillShape)
            .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .graphicsLayer {
                    if (!reducedMotion) {
                        val s = 0.92f + 0.12f * spin
                        scaleX = s
                        scaleY = s
                        rotationZ = -16f * (1f - state.progress)
                    }
                }
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(badgeTop, badgeBottom)))
                .border(0.65.dp, Color.White.copy(alpha = if (dark) 0.28f else 0.40f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = cs.onPrimary, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(10.dp))
        AnimatedContent(
            state.armed,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn() togetherWith fadeOut()
                } else {
                    (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
                }
            },
            label = "hint",
        ) { on ->
            Text(
                if (on) armedHint else hint,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                color = if (on) cs.primary else cs.onSurfaceVariant,
            )
        }
    }
}
