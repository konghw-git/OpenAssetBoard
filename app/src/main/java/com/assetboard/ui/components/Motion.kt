package com.assetboard.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import android.content.Context
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

/**
 * The app's motion vocabulary. Everything that moves picks from here, so a card folding, a page
 * arriving and a thumb sliding share one hand: a fast start, a long soft settle.
 */
object Motion {
    /** Material's emphasized curve: leaves at once, lands softly. For anything that moves on screen. */
    val Emphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    /** For things entering: nearly all of the movement in the first third. */
    val Decelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    /** For things leaving: a quick, quiet exit. */
    val Accelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    const val SHORT = 150
    const val MEDIUM = 240
    const val LONG = 340

    /** Critically damped spring (no overshoot) for state transitions, sizes, and settling. */
    fun <T> soft(): SpringSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    /** Under-damped spring (~0.78) reserved for gesture-driven releases that carry physical momentum. */
    fun <T> bouncy(): SpringSpec<T> = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
    /** Fast, nearly critically damped spring for small controls and press release. */
    fun <T> snappy(): SpringSpec<T> = spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessMedium)
}

private fun isReducedMotionEnabled(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

/** True when system animator duration scale is turned off (refreshed dynamically on ON_RESUME). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var reduced by remember(context) { mutableStateOf(isReducedMotionEnabled(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reduced = isReducedMotionEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return reduced
}

/**
 * Fades and lifts content in on first composition, [index] steps of 26 ms apart, so a page of
 * cards arrives as a cascade; it also grows the last two percent. Under Reduced Motion it renders
 * immediately without spatial displacement.
 */
fun Modifier.appear(index: Int, enabled: Boolean = true): Modifier = composed {
    if (!enabled || rememberReducedMotion()) return@composed this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((index.coerceIn(0, 6) * 26).toLong())
        progress.animateTo(1f, tween(Motion.MEDIUM, easing = Motion.Decelerate))
    }
    val lift = 10.dp
    graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * lift.toPx()
        val s = 0.98f + 0.02f * p
        scaleX = s
        scaleY = s
    }
}

/**
 * Responds immediately on pointer-down and returns cleanly with a crisp spring on release;
 * a pointer hovering over it lifts it a hair instead.
 */
fun Modifier.pressScale(source: MutableInteractionSource, pressed: Float = 0.97f): Modifier = composed {
    val isPressed by source.collectIsPressedAsState()
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        when { isPressed -> pressed; hovered || focused -> 1.015f; else -> 1f },
        if (isPressed) spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh) else Motion.snappy(),
        label = "press",
    )
    hoverable(source).graphicsLayer { scaleX = scale; scaleY = scale }
}

/**
 * Show the actual amount on entry and interpolate subsequent balance changes.
 */
@Composable
fun animatedCents(target: Long, durationMs: Int = 420): Long {
    val reduced = rememberReducedMotion()
    var shown by remember { mutableLongStateOf(target) }
    val progress = remember { Animatable(0f) }
    if (reduced) {
        shown = target
        return target
    }
    LaunchedEffect(target, reduced) {
        val from = shown
        if (from == target) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMs, easing = Motion.Emphasized)) {
            shown = (from.toDouble() * (1.0 - value) + target.toDouble() * value).toLong()
        }
        shown = target
    }
    return shown
}

/**
 * Tilts the content toward the finger while it is held, as a card on a table would, and springs
 * flat again on release. It only watches the pointer, so taps and drags inside still work; a
 * drag the list takes for a scroll lets the card settle at once.
 */
fun Modifier.tilt(maxDegrees: Float = 4f): Modifier = composed {
    if (rememberReducedMotion()) return@composed this
    var target by remember { mutableStateOf(Offset.Zero) }
    val spec: SpringSpec<Float> = if (target == Offset.Zero) Motion.bouncy() else Motion.snappy()
    val x by animateFloatAsState(target.x, spec, label = "tiltX")
    val y by animateFloatAsState(target.y, spec, label = "tiltY")
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            fun at(p: Offset) {
                target = Offset(
                    (p.x / size.width * 2f - 1f).coerceIn(-1f, 1f),
                    (p.y / size.height * 2f - 1f).coerceIn(-1f, 1f),
                )
            }
            at(down.position)
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed || c.isConsumed) break
                at(c.position)
            }
            target = Offset.Zero
        }
    }.graphicsLayer {
        cameraDistance = 16f * density
        rotationY = x * maxDegrees
        rotationX = -y * maxDegrees
    }
}

/**
 * Text that changes when a view switches: it rolls like a counter, the old value leaving through
 * the top of its own line as the new one comes up from below, clipped to that line so the two
 * never stack. Equal text never animates.
 */
@Composable
fun SwapText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
) {
    val alignment = if (textAlign == TextAlign.End) Alignment.CenterEnd else Alignment.CenterStart
    if (rememberReducedMotion()) {
        Box(modifier, contentAlignment = alignment) {
            Text(text, style = style, color = color, textAlign = textAlign, maxLines = 1)
        }
        return
    }
    AnimatedContent(
        text,
        modifier,
        transitionSpec = {
            (slideInVertically(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { it } + fadeIn(tween(200, delayMillis = 60))) togetherWith
                (slideOutVertically(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { -it } + fadeOut(tween(160))) using
                SizeTransform(clip = true)
        },
        contentAlignment = alignment,
        label = "swap",
    ) { t ->
        Text(t, style = style, color = color, textAlign = textAlign, maxLines = 1)
    }
}
