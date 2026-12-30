package com.assetboard.ui.todo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.assetboard.data.Todo
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.theme.NumberStyle
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal val LocalTodoMergeDrag = staticCompositionLocalOf<TodoMergeDragState?> { null }

internal data class TodoMergeSettling(
    val item: Todo,
    val count: Int,
    val bounds: Rect,
    val fromRootTopLeft: Offset,
    val toRootTopLeft: Offset,
    val toScale: Float,
    val merged: Boolean,
)

/**
 * Root-owned gesture for merging one or more ordinary open todos directly into another open todo
 * as checklist items. Long-pressing a todo header picks it up: releasing without moving toggles
 * selection ([onHold]); dragging over any other open todo card highlights it and drops the
 * dragged todo(s) into its checklist ([onMerge]).
 */
@Stable
internal class TodoMergeDragState(
    private val scope: CoroutineScope,
    private val haptic: HapticFeedback,
    private val edge: Float,
    private val slop: Float,
    private val maxGrabY: Float,
    private val maxScrollPxPerSec: Float,
) {
    /** The todo held by a long press (even before moving past [slop]). */
    var source by mutableStateOf<Todo?>(null)
        private set
    /** True once the pointer has moved past [slop] and entered active drag-to-merge mode. */
    var active by mutableStateOf(false)
        private set
    /** All todo IDs carried along with this drag (in screen order). */
    var carriedIds by mutableStateOf<List<String>>(emptyList())
        private set
    var pointer by mutableStateOf(Offset.Zero)
        private set
    /** The target todo ID the dragged todo(s) will merge into if released now. */
    var targetId by mutableStateOf<String?>(null)
        private set
    /** Visual-only post-drop settling snapshot (~150ms scale/fade exit after synchronous merge). */
    var settling by mutableStateOf<TodoMergeSettling?>(null)
        private set
    private val settleAnim = Animatable(0f)
    val settleProgress: Float get() = settleAnim.value
    var reducedMotion: Boolean = false
    var originalBounds = Rect.Zero
        private set
    var grab = Offset.Zero
        private set
    var hostOrigin = Offset.Zero
    var viewport: Rect? = null
    val handles = mutableMapOf<String, Rect>()
    val cards = mutableMapOf<String, Rect>()
    var todos: Map<String, Todo> = emptyMap()
    var mergeableSources: Set<String> = emptySet()
    var mergeableTargets: Set<String> = emptySet()
    var isBlocked: () -> Boolean = { false }
    var resolveCarry: (String) -> List<String> = { listOf(it) }
    var onStart: (String) -> Unit = {}
    var onHold: (String) -> Unit = {}
    var onMerge: (targetId: String, ids: List<String>) -> Unit = { _, _ -> }
    var scroll: suspend (Float) -> Unit = {}

    private var startPointer = Offset.Zero
    private var scroller: Job? = null
    private var settleJob: Job? = null
    private var releasedAt = 0L
    private var released: String? = null

    fun cancelSettling() {
        settleJob?.cancel()
        settleJob = null
        settling = null
    }

    fun ownsClick(id: String): Boolean =
        source?.id == id || (released == id && System.nanoTime() - releasedAt < 300_000_000L)

    fun isHeldStatic(id: String): Boolean = !active && source?.id == id

    fun isSourceDimmed(id: String): Boolean = active && id in carriedIds

    fun isTarget(id: String): Boolean = active && targetId == id

    fun sourceAt(point: Offset): Todo? = handles.entries.firstOrNull { (id, rect) ->
        rect.contains(point) && id in mergeableSources
    }?.key?.let(todos::get)

    fun start(todo: Todo, point: Offset) {
        val bounds = cards[todo.id] ?: handles[todo.id] ?: return
        cancelSettling()
        val ids = resolveCarry(todo.id).ifEmpty { listOf(todo.id) }
        originalBounds = bounds
        source = todo
        carriedIds = ids
        active = false
        startPointer = point
        pointer = point
        grab = Offset(
            (point.x - bounds.left).coerceIn(0f, bounds.width),
            (point.y - bounds.top).coerceIn(0f, bounds.height.coerceAtMost(maxGrabY)),
        )
        onStart(todo.id)
        haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        scroller?.cancel()
        scroller = scope.launch {
            var lastNanos = 0L
            while (isActive && source != null) {
                val dtSec = withFrameNanos { now ->
                    val dt = if (lastNanos == 0L) (1f / 60f) else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNanos = now
                    dt
                }
                if (!active) continue
                val vp = viewport ?: continue
                val factor = when {
                    pointer.x !in vp.left..vp.right -> 0f
                    pointer.y < vp.top + edge -> -((vp.top + edge - pointer.y) / edge).coerceIn(0f, 1f)
                    pointer.y > vp.bottom - edge -> ((pointer.y - vp.bottom + edge) / edge).coerceIn(0f, 1f)
                    else -> 0f
                }
                if (factor != 0f) scroll(factor * maxScrollPxPerSec * dtSec)
                updateTarget()
            }
        }
    }

    fun move(point: Offset) {
        if (source == null) return
        pointer = point
        if (!active && (point - startPointer).getDistance() >= slop) {
            active = true
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
        if (active) updateTarget()
    }

    private fun updateTarget() {
        val held = source ?: return
        val excluded = carriedIds.toSet() + held.id
        val next = cards.entries.firstOrNull { (id, rect) ->
            id in mergeableTargets && id !in excluded && rect.contains(pointer)
        }?.key
        if (next != targetId && next != null) {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
        targetId = next
    }

    fun finish(cancelled: Boolean) {
        val held = source ?: return
        val wasActive = active
        val into = targetId
        val ids = carriedIds
        val fromRootTopLeft = pointer - grab
        val bounds = originalBounds
        scroller?.cancel()
        released = held.id
        releasedAt = System.nanoTime()
        source = null
        active = false
        carriedIds = emptyList()
        targetId = null
        val didMerge = !cancelled && wasActive && into != null && into in mergeableTargets && into !in ids
        if (!cancelled) {
            when {
                !wasActive -> onHold(held.id)
                didMerge -> {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onMerge(into!!, ids)
                }
            }
        }
        if (!reducedMotion && wasActive) {
            val vp = viewport
            fun inViewport(r: Rect): Boolean = vp == null || (r.bottom >= vp.top && r.top <= vp.bottom)
            val toRootTopLeft = if (didMerge) {
                cards[into!!]?.takeIf(::inViewport)?.let { targetRect ->
                    Offset(
                        targetRect.left + (targetRect.width - bounds.width) * 0.5f,
                        targetRect.center.y - 24f,
                    )
                } ?: fromRootTopLeft
            } else {
                cards[held.id]?.takeIf(::inViewport)?.topLeft ?: fromRootTopLeft
            }
            val toScale = if (didMerge) 0.86f else 0.94f
            settleJob?.cancel()
            settling = TodoMergeSettling(
                item = held,
                count = ids.size.coerceAtLeast(1),
                bounds = bounds,
                fromRootTopLeft = fromRootTopLeft,
                toRootTopLeft = toRootTopLeft,
                toScale = toScale,
                merged = didMerge,
            )
            settleJob = scope.launch {
                settleAnim.snapTo(0f)
                settleAnim.animateTo(1f, tween(durationMillis = Motion.SHORT, easing = Motion.Emphasized))
                settling = null
            }
        }
    }
}

@Composable
internal fun rememberTodoMergeDragState(
    todos: List<Todo>,
    mergeableSources: Set<String>,
    mergeableTargets: Set<String>,
    isBlocked: () -> Boolean = { false },
    resolveCarry: (String) -> List<String>,
    scroll: suspend (Float) -> Unit,
    onStart: (String) -> Unit = {},
    onHold: (String) -> Unit,
    onMerge: (targetId: String, ids: List<String>) -> Unit,
): TodoMergeDragState {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val edge = with(density) { 72.dp.toPx() }
    val slop = with(density) { 10.dp.toPx() }
    val maxGrabY = with(density) { 48.dp.toPx() }
    val maxScrollPxPerSec = with(density) { 540.dp.toPx() }
    val state = remember { TodoMergeDragState(scope, haptic, edge, slop, maxGrabY, maxScrollPxPerSec) }
    state.todos = remember(todos) { todos.associateBy { it.id } }
    state.reducedMotion = rememberReducedMotion()
    state.mergeableSources = mergeableSources
    state.mergeableTargets = mergeableTargets
    state.isBlocked = isBlocked
    state.resolveCarry = resolveCarry
    state.scroll = scroll
    state.onStart = onStart
    state.onHold = onHold
    state.onMerge = onMerge
    DisposableEffect(state) {
        onDispose {
            state.finish(cancelled = true)
            state.cancelSettling()
        }
    }
    return state
}

internal fun Modifier.todoMergeDragHost(state: TodoMergeDragState): Modifier =
    onGloballyPositioned { state.hostOrigin = it.boundsInRoot().topLeft }.pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (state.isBlocked()) return@awaitEachGesture
            val source = state.sourceAt(down.position + state.hostOrigin) ?: return@awaitEachGesture
            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            if (state.isBlocked()) return@awaitEachGesture
            state.start(source, held.position + state.hostOrigin)
            try {
                var finished = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == held.id } ?: break
                    if (change.isConsumed) break
                    event.changes.forEach { if (it.id != held.id) it.consume() }
                    if (!change.pressed) {
                        finished = change.previousPressed
                        change.consume()
                        break
                    }
                    state.move(change.position + state.hostOrigin)
                    change.consume()
                }
                state.finish(cancelled = !finished)
            } finally {
                state.finish(cancelled = true)
            }
        }
    }

internal fun Modifier.todoMergeViewport(state: TodoMergeDragState): Modifier =
    onGloballyPositioned { state.viewport = it.boundsInRoot() }

/** Registers a todo card's full bounds as a drop target for merging another todo into it. */
internal fun Modifier.todoMergeTarget(todoId: String): Modifier = composed {
    val state = LocalTodoMergeDrag.current ?: return@composed this
    DisposableEffect(state, todoId) { onDispose { state.cards.remove(todoId) } }
    onGloballyPositioned { state.cards[todoId] = it.boundsInRoot() }
}

/** Registers a todo card's header bounds as the long-press pick-up zone for merge-dragging. */
internal fun Modifier.todoMergeHandle(todoId: String, enabled: Boolean = true): Modifier = composed {
    val state = LocalTodoMergeDrag.current ?: return@composed this
    DisposableEffect(state, todoId, enabled) {
        if (!enabled) state.handles.remove(todoId)
        onDispose { state.handles.remove(todoId) }
    }
    if (!enabled) this else onGloballyPositioned { state.handles[todoId] = it.boundsInRoot() }
}

/**
 * Floating compact Liquid Glass card preview shown while actively dragging one or more todos to
 * merge into another todo's checklist, preserving the source todo's semantic emblem.
 */
@Composable
internal fun TodoMergeDragPreview(state: TodoMergeDragState) {
    val activeItem = state.source?.takeIf { state.active }
    val snap = if (activeItem == null) state.settling else null
    val item = activeItem ?: snap?.item ?: return
    val isSettling = snap != null
    val density = LocalDensity.current
    val reducedMotion = rememberReducedMotion()
    val shape = RoundedCornerShape(18.dp)
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val glassStyle = glass
    val lift = remember(item.id) { Animatable(if (reducedMotion || isSettling) 1f else 0f) }
    LaunchedEffect(item.id, reducedMotion, isSettling) {
        if (reducedMotion || isSettling) lift.snapTo(1f)
        else lift.animateTo(1f, Motion.snappy())
    }
    val settleP = if (isSettling) state.settleProgress else 0f
    val bounds = snap?.bounds ?: state.originalBounds
    val count = snap?.count ?: state.carriedIds.size.coerceAtLeast(1)
    val targetTitle = if (isSettling) null else state.targetId?.let { state.todos[it]?.title?.take(10) }
    val activeBorder = snap?.merged ?: (targetTitle != null)
    val surfaceFill = glassStyle.floatFill.copy(alpha = (glassStyle.floatFill.alpha + 0.10f).coerceAtMost(0.97f))
    val borderColor = if (activeBorder) {
        cs.primary.copy(alpha = if (dark) 0.82f else 0.72f)
    } else {
        cs.primary.copy(alpha = if (dark) 0.42f else 0.34f)
    }
    val shadowElev = if (isSettling) {
        18.dp * (1f - settleP * 0.7f)
    } else {
        8.dp + 10.dp * lift.value
    }

    Column(
        Modifier
            .zIndex(11f)
            .then(if (isSettling) Modifier.clearAndSetSemantics {} else Modifier)
            .offset {
                val p = if (snap != null) {
                    val rootTopLeft = snap.fromRootTopLeft + (snap.toRootTopLeft - snap.fromRootTopLeft) * settleP
                    rootTopLeft - state.hostOrigin
                } else {
                    state.pointer - state.grab - state.hostOrigin
                }
                IntOffset(p.x.roundToInt(), p.y.roundToInt())
            }
            .width(with(density) { bounds.width.toDp() }),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    if (snap != null) {
                        val s = 1.028f + (snap.toScale - 1.028f) * settleP
                        scaleX = s
                        scaleY = s
                        rotationZ = -1.0f * (1f - settleP)
                        alpha = (1f - settleP).coerceIn(0f, 1f)
                    } else if (!reducedMotion) {
                        val s = 1f + 0.028f * lift.value
                        scaleX = s
                        scaleY = s
                        rotationZ = -1.0f * lift.value
                    }
                }
                .shadow(
                    shadowElev,
                    shape,
                    ambientColor = cs.primary.copy(alpha = 0.25f),
                    spotColor = cs.primary.copy(alpha = 0.38f),
                )
                .clip(shape)
                .background(surfaceFill)
                .drawBehind {
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (dark) 0.08f else 0.36f),
                            0.5f to Color.Transparent,
                        ),
                    )
                }
                .border(if (activeBorder) 1.25.dp else 0.85.dp, borderColor, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (item.important) {
                val errorColor = cs.error
                Canvas(Modifier.size(18.dp)) {
                    val side = 13.dp.toPx()
                    val corner = 3.8.dp.toPx()
                    val topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f)
                    rotate(45f) {
                        drawRoundRect(
                            color = errorColor.copy(alpha = 0.12f),
                            topLeft = topLeft,
                            size = Size(side, side),
                            cornerRadius = CornerRadius(corner, corner),
                        )
                        drawRoundRect(
                            color = errorColor,
                            topLeft = topLeft,
                            size = Size(side, side),
                            cornerRadius = CornerRadius(corner, corner),
                            style = Stroke(width = 1.65.dp.toPx()),
                        )
                    }
                    drawCircle(color = errorColor, radius = 1.3.dp.toPx(), center = center)
                }
            } else {
                Box(
                    Modifier
                        .size(17.dp)
                        .clip(CheckSquircleShape)
                        .background(cs.primary.copy(alpha = 0.10f))
                        .border(1.55.dp, cs.primary, CheckSquircleShape),
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                item.title,
                style = todoTitleStyle,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (count > 1) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "$count 条",
                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(cs.primary)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        if (!isSettling) {
            val hint = if (targetTitle != null) {
                val prefix = if (count > 1) "$count 条并入" else "并入"
                "$prefix「$targetTitle」"
            } else {
                "拖到其他待办上，并入为检查项"
            }
            val pillShape = RoundedCornerShape(50)
            val pillBg = if (targetTitle != null) cs.primary else cs.inverseSurface
            val pillFg = if (targetTitle != null) cs.onPrimary else cs.inverseOnSurface
            Text(
                hint,
                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                fontWeight = FontWeight.SemiBold,
                color = pillFg,
                maxLines = 1,
                modifier = Modifier
                    .padding(start = 12.dp, top = 6.dp)
                    .shadow(6.dp, pillShape)
                    .clip(pillShape)
                    .background(pillBg)
                    .border(0.65.dp, Color.White.copy(alpha = 0.22f), pillShape)
                    .padding(horizontal = 11.dp, vertical = 3.5.dp),
            )
        }
    }
}
