package com.assetboard.ui.todo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.assetboard.data.Todo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal val LocalTodoMergeDrag = staticCompositionLocalOf<TodoMergeDragState?> { null }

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
    private var releasedAt = 0L
    private var released: String? = null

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
            while (isActive && source != null) {
                withFrameNanos { }
                if (!active) continue
                val vp = viewport ?: continue
                val speed = when {
                    pointer.x !in vp.left..vp.right -> 0f
                    pointer.y < vp.top + edge -> -((vp.top + edge - pointer.y) / edge).coerceIn(0f, 1f) * 18f
                    pointer.y > vp.bottom - edge -> ((pointer.y - vp.bottom + edge) / edge).coerceIn(0f, 1f) * 18f
                    else -> 0f
                }
                if (speed != 0f) scroll(speed)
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
        scroller?.cancel()
        released = held.id
        releasedAt = System.nanoTime()
        source = null
        active = false
        carriedIds = emptyList()
        targetId = null
        if (cancelled) return
        when {
            !wasActive -> onHold(held.id)
            into != null && into in mergeableTargets && into !in ids -> {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onMerge(into, ids)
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
    val state = remember { TodoMergeDragState(scope, haptic, edge, slop, maxGrabY) }
    state.todos = remember(todos) { todos.associateBy { it.id } }
    state.mergeableSources = mergeableSources
    state.mergeableTargets = mergeableTargets
    state.isBlocked = isBlocked
    state.resolveCarry = resolveCarry
    state.scroll = scroll
    state.onStart = onStart
    state.onHold = onHold
    state.onMerge = onMerge
    DisposableEffect(state) { onDispose { state.finish(cancelled = true) } }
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
 * Floating compact card preview shown while actively dragging one or more todos to merge into
 * another todo's checklist.
 */
@Composable
internal fun TodoMergeDragPreview(state: TodoMergeDragState) {
    val item = state.source?.takeIf { state.active } ?: return
    val density = LocalDensity.current
    val shape = RoundedCornerShape(16.dp)
    val cs = MaterialTheme.colorScheme
    val lift = remember(item.id) { Animatable(0f) }
    LaunchedEffect(item.id) { lift.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)) }
    val count = state.carriedIds.size.coerceAtLeast(1)
    val targetTitle = state.targetId?.let { state.todos[it]?.title?.take(10) }

    Column(
        Modifier
            .zIndex(11f)
            .offset {
                val p = state.pointer - state.grab - state.hostOrigin
                IntOffset(p.x.roundToInt(), p.y.roundToInt())
            }
            .width(with(density) { state.originalBounds.width.toDp() }),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val s = 1f + 0.03f * lift.value
                    scaleX = s
                    scaleY = s
                    rotationZ = -1.2f * lift.value
                }
                .shadow(8.dp + 10.dp * lift.value, shape, spotColor = cs.primary.copy(alpha = 0.35f))
                .background(cs.surfaceContainerHigh, shape)
                .border(1.2.dp, cs.primary.copy(alpha = if (targetTitle != null) 0.72f else 0.35f), shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(16.dp)
                    .clip(CheckSquircleShape)
                    .border(1.5.dp, cs.primary, CheckSquircleShape),
            )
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
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(cs.primary)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        val hint = if (targetTitle != null) {
            val prefix = if (count > 1) "$count 条并入" else "并入"
            "$prefix「$targetTitle」"
        } else {
            "拖到其他待办上，并入为检查项"
        }
        Text(
            hint,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = cs.onPrimary,
            maxLines = 1,
            modifier = Modifier
                .padding(start = 12.dp, top = 6.dp)
                .shadow(4.dp, RoundedCornerShape(50))
                .clip(RoundedCornerShape(50))
                .background(if (targetTitle != null) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.88f))
                .padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}
