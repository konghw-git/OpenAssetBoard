package com.assetboard.ui.todo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.zIndex
import com.assetboard.data.ChecklistItem
import com.assetboard.data.ExtractPlacement
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.rememberReducedMotion
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate

internal data class ChecklistDrop(val todoId: String, val beforeId: String?)

internal data class ChecklistExtractDrop(
    val placement: ExtractPlacement?,
    /** Root-space Y coordinate of the insertion indicator line (null in single-card detail view). */
    val indicatorY: Float? = null,
    val indicatorLeft: Float = 0f,
    val indicatorRight: Float = 0f,
)

internal data class ChecklistSettling(
    val item: ChecklistItem,
    val bounds: Rect,
    val fromRootTopLeft: Offset,
    val toRootTopLeft: Offset,
    val toScale: Float,
    val extracting: Boolean,
    val activeBorder: Boolean,
)

internal val LocalChecklistDrag = staticCompositionLocalOf<ChecklistDragState?> { null }

/** Root-owned gesture: the item may scroll out of the lazy list without cancelling the drag. */
@Stable
internal class ChecklistDragState(
    private val scope: CoroutineScope,
    private val haptic: HapticFeedback,
    private val edge: Float,
    private val edgeBand: Float,
    private val parentTopBand: Float,
    private val indicatorPad: Float,
    private val dragSlop: Float,
    private val maxScrollPxPerSec: Float,
) {
    var item by mutableStateOf<ChecklistItem?>(null)
        private set
    var pointer by mutableStateOf(Offset.Zero)
        private set
    var drop by mutableStateOf<ChecklistDrop?>(null)
        private set
    /** Non-null when releasing now extracts the held item into a standalone todo (at [ChecklistExtractDrop.placement]). */
    var extract by mutableStateOf<ChecklistExtractDrop?>(null)
        private set
    /** Visual-only post-drop settling snapshot (~150ms scale/fade exit after synchronous persistence). */
    var settling by mutableStateOf<ChecklistSettling?>(null)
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
    val rows = mutableMapOf<String, Rect>()
    val handles = mutableMapOf<String, Rect>()
    val cards = mutableMapOf<String, Rect>()
    var items: Map<String, ChecklistItem> = emptyMap()
    var todoTitles: Map<String, String> = emptyMap()
    var todoSections: Map<String, String?> = emptyMap()
    var todoPlanDates: Map<String, LocalDate?> = emptyMap()
    var overrideSection: Boolean = false
    var overridePlanDate: Boolean = false
    var allowBetweenCards: Boolean = false
    var allowed: Set<String> = emptySet()
    var onMove: (String, String, String?) -> Unit = { _, _, _ -> }
    var onExtract: (String, ExtractPlacement?) -> Unit = { _, _ -> }
    var onStart: () -> Unit = {}
    var scroll: suspend (Float) -> Unit = {}

    private var startPointer = Offset.Zero
    private var movedPastSlop = false
    private var scroller: Job? = null
    private var settleJob: Job? = null
    private var releasedAt = 0L
    private var released: String? = null

    fun cancelSettling() {
        settleJob?.cancel()
        settleJob = null
        settling = null
    }

    fun ownsClick(id: String) = item?.id == id || (released == id && System.nanoTime() - releasedAt < 300_000_000L)

    fun sourceAt(point: Offset): ChecklistItem? = handles.entries.firstOrNull { (id, rect) ->
        rect.contains(point) && items[id]?.todoId in allowed
    }?.key?.let(items::get)

    fun start(source: ChecklistItem, point: Offset) {
        originalBounds = rows[source.id] ?: return
        cancelSettling()
        item = source
        startPointer = point
        pointer = point
        movedPastSlop = false
        drop = null
        extract = null
        grab = point - originalBounds.topLeft
        onStart()
        haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        scroller?.cancel()
        scroller = scope.launch {
            var lastNanos = 0L
            while (isActive && item != null) {
                val dtSec = withFrameNanos { now ->
                    val dt = if (lastNanos == 0L) (1f / 60f) else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNanos = now
                    dt
                }
                if (!movedPastSlop) continue
                val bounds = viewport ?: continue
                val factor = when {
                    pointer.x !in bounds.left..bounds.right -> 0f
                    pointer.y < bounds.top + edge -> -((bounds.top + edge - pointer.y) / edge).coerceIn(0f, 1f)
                    pointer.y > bounds.bottom - edge -> ((pointer.y - bounds.bottom + edge) / edge).coerceIn(0f, 1f)
                    else -> 0f
                }
                if (factor != 0f) scroll(factor * maxScrollPxPerSec * dtSec)
                updateTarget()
            }
        }
    }

    fun move(point: Offset) {
        pointer = point
        if (!movedPastSlop && (point - startPointer).getDistance() >= dragSlop) {
            movedPastSlop = true
        }
        updateTarget()
    }

    private fun applyExtract(next: ChecklistExtractDrop) {
        val prev = extract
        if (prev == null || prev.placement != next.placement) {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
        extract = next
        if (drop != null) drop = null
    }

    private fun sameGroupGap(aId: String, bId: String): Boolean =
        (!overrideSection || todoSections[aId] == todoSections[bId]) &&
            (!overridePlanDate || todoPlanDates[aId] == todoPlanDates[bId])

    private fun extractAbove(
        owner: String,
        rect: Rect,
        visibleCards: List<Map.Entry<String, Rect>>,
    ): ChecklistExtractDrop {
        val idx = visibleCards.indexOfFirst { it.key == owner }
        val prev = if (idx > 0) visibleCards[idx - 1] else null
        val indicatorY = if (prev != null && sameGroupGap(prev.key, owner)) {
            (prev.value.bottom + rect.top) / 2f
        } else {
            rect.top - indicatorPad
        }
        val placement = ExtractPlacement(
            beforeTodoId = owner,
            overrideSection = overrideSection,
            sectionId = if (overrideSection) todoSections[owner] else null,
            overridePlanDate = overridePlanDate,
            planDate = if (overridePlanDate) todoPlanDates[owner] else null,
        )
        return ChecklistExtractDrop(placement, indicatorY, rect.left, rect.right)
    }

    private fun extractBelow(
        owner: String,
        rect: Rect,
        visibleCards: List<Map.Entry<String, Rect>>,
    ): ChecklistExtractDrop {
        val idx = visibleCards.indexOfFirst { it.key == owner }
        val next = if (idx >= 0 && idx < visibleCards.lastIndex) visibleCards[idx + 1] else null
        if (next != null && sameGroupGap(owner, next.key)) {
            // Canonicalize adjacent same-group boundary to "before next" so crossing the gap is seamless.
            val placement = ExtractPlacement(
                beforeTodoId = next.key,
                overrideSection = overrideSection,
                sectionId = if (overrideSection) todoSections[next.key] else null,
                overridePlanDate = overridePlanDate,
                planDate = if (overridePlanDate) todoPlanDates[next.key] else null,
            )
            return ChecklistExtractDrop(placement, (rect.bottom + next.value.top) / 2f, rect.left, rect.right)
        }
        val placement = ExtractPlacement(
            afterTodoId = owner,
            overrideSection = overrideSection,
            sectionId = if (overrideSection) todoSections[owner] else null,
            overridePlanDate = overridePlanDate,
            planDate = if (overridePlanDate) todoPlanDates[owner] else null,
        )
        return ChecklistExtractDrop(placement, rect.bottom + indicatorPad, rect.left, rect.right)
    }

    private fun resolveListExtractSlot(
        y: Float,
        visibleCards: List<Map.Entry<String, Rect>>,
    ): ChecklistExtractDrop {
        if (visibleCards.isEmpty()) return ChecklistExtractDrop(placement = null)
        val idx = visibleCards.indexOfFirst { y < it.value.center.y }
        if (idx == 0) {
            val first = visibleCards[0]
            return extractAbove(first.key, first.value, visibleCards)
        }
        if (idx < 0) {
            val last = visibleCards.last()
            return extractBelow(last.key, last.value, visibleCards)
        }
        val prev = visibleCards[idx - 1]
        val curr = visibleCards[idx]
        return if (sameGroupGap(prev.key, curr.key) || y >= (prev.value.bottom + curr.value.top) / 2f) {
            extractAbove(curr.key, curr.value, visibleCards)
        } else {
            extractBelow(prev.key, prev.value, visibleCards)
        }
    }

    private fun updateTarget() {
        val held = item ?: return
        // Require a deliberate movement threshold past long-press pickup so a static press near a
        // card edge never accidentally extracts a checklist item into a standalone todo, and clear
        // targets when the pointer leaves the viewport horizontally (e.g. wide-layout sidebar).
        val vp = viewport
        if (!movedPastSlop || (vp != null && pointer.x !in vp.left..vp.right)) {
            extract = null
            drop = null
            return
        }
        val visibleCards = cards.entries
            .filter { (id, _) -> id in allowed }
            .sortedBy { it.value.top }

        val hit = visibleCards.firstOrNull { (_, rect) -> rect.contains(pointer) }
        if (hit != null) {
            val (owner, rect) = hit
            if (allowBetweenCards) {
                val isSource = owner == held.todoId
                val topZone = if (isSource) {
                    parentTopBand.coerceAtMost(rect.height * 0.14f)
                } else {
                    edgeBand.coerceAtMost(rect.height * 0.24f)
                }
                val bottomZone = if (isSource) 0f else edgeBand.coerceAtMost(rect.height * 0.24f)
                when {
                    topZone > 0f && pointer.y < rect.top + topZone -> {
                        applyExtract(extractAbove(owner, rect, visibleCards))
                        return
                    }
                    bottomZone > 0f && pointer.y > rect.bottom - bottomZone -> {
                        applyExtract(extractBelow(owner, rect, visibleCards))
                        return
                    }
                }
            }
            val before = rows.entries
                .filter { (id, _) -> id != held.id && items[id]?.todoId == owner }
                .sortedBy { it.value.top }
                .firstOrNull { pointer.y < it.value.center.y }
                ?.key
            val next = ChecklistDrop(owner, before)
            if (next != drop) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            extract = null
            drop = next
            return
        }

        if (!allowBetweenCards) {
            applyExtract(ChecklistExtractDrop(placement = null))
            return
        }
        applyExtract(resolveListExtractSlot(pointer.y, visibleCards))
    }

    fun finish(cancelled: Boolean) {
        val held = item ?: return
        val wasMoved = movedPastSlop
        val target = drop
        val letsGo = extract
        val fromRootTopLeft = pointer - grab
        val bounds = originalBounds
        scroller?.cancel()
        released = held.id
        releasedAt = System.nanoTime()
        item = null
        movedPastSlop = false
        drop = null
        extract = null
        val validAction = !cancelled && wasMoved && held.todoId in allowed
        val didExtract = validAction && letsGo != null
        val didMove = validAction && !didExtract && target != null && target.todoId in allowed
        if (didExtract) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            onExtract(held.id, letsGo!!.placement)
        } else if (didMove) {
            if (target!!.todoId != held.todoId) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            onMove(held.id, target.todoId, target.beforeId)
        }
        if (!reducedMotion && wasMoved) {
            val vp = viewport
            fun inViewport(r: Rect): Boolean = vp == null || (r.bottom >= vp.top && r.top <= vp.bottom)
            val toRootTopLeft = when {
                didExtract -> letsGo?.indicatorY?.let { y ->
                    Offset(letsGo.indicatorLeft, y - bounds.height * 0.5f)
                } ?: fromRootTopLeft
                didMove -> rows[held.id]?.takeIf(::inViewport)?.topLeft
                    ?: cards[target!!.todoId]?.takeIf(::inViewport)?.let {
                        Offset(it.left, (it.bottom - bounds.height).coerceAtLeast(it.top))
                    }
                    ?: fromRootTopLeft
                else -> rows[held.id]?.takeIf(::inViewport)?.topLeft ?: fromRootTopLeft
            }
            val toScale = when {
                didExtract -> 0.94f
                didMove -> 0.97f
                else -> 0.92f
            }
            settleJob?.cancel()
            settling = ChecklistSettling(
                item = held,
                bounds = bounds,
                fromRootTopLeft = fromRootTopLeft,
                toRootTopLeft = toRootTopLeft,
                toScale = toScale,
                extracting = didExtract,
                activeBorder = didExtract || (didMove && target!!.todoId != held.todoId),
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
internal fun rememberChecklistDragState(
    items: List<ChecklistItem>,
    allowed: Set<String>,
    scroll: suspend (Float) -> Unit,
    todoTitles: Map<String, String> = emptyMap(),
    todoSections: Map<String, String?> = emptyMap(),
    todoPlanDates: Map<String, LocalDate?> = emptyMap(),
    overrideSection: Boolean = false,
    overridePlanDate: Boolean = false,
    allowBetweenCards: Boolean = false,
    onStart: () -> Unit = {},
    onMove: (String, String, String?) -> Unit,
    onExtract: (String, ExtractPlacement?) -> Unit = { _, _ -> },
): ChecklistDragState {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val edge = with(density) { 64.dp.toPx() }
    val edgeBand = with(density) { 12.dp.toPx() }
    val parentTopBand = with(density) { 8.dp.toPx() }
    val indicatorPad = with(density) { 4.dp.toPx() }
    val dragSlop = with(density) { 6.dp.toPx() }
    val maxScrollPxPerSec = with(density) { 540.dp.toPx() }
    val state = remember {
        ChecklistDragState(
            scope = scope,
            haptic = haptic,
            edge = edge,
            edgeBand = edgeBand,
            parentTopBand = parentTopBand,
            indicatorPad = indicatorPad,
            dragSlop = dragSlop,
            maxScrollPxPerSec = maxScrollPxPerSec,
        )
    }
    state.items = remember(items) { items.associateBy { it.id } }
    state.reducedMotion = rememberReducedMotion()
    state.todoTitles = todoTitles
    state.todoSections = todoSections
    state.todoPlanDates = todoPlanDates
    state.overrideSection = overrideSection
    state.overridePlanDate = overridePlanDate
    state.allowBetweenCards = allowBetweenCards
    state.allowed = allowed
    state.scroll = scroll
    state.onStart = onStart
    state.onMove = onMove
    state.onExtract = onExtract
    DisposableEffect(state) {
        onDispose {
            state.finish(cancelled = true)
            state.cancelSettling()
        }
    }
    return state
}

internal fun Modifier.checklistDragHost(state: ChecklistDragState): Modifier =
    onGloballyPositioned { state.hostOrigin = it.boundsInRoot().topLeft }.pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val source = state.sourceAt(down.position + state.hostOrigin) ?: return@awaitEachGesture
            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            state.start(source, held.position + state.hostOrigin)
            try {
                var finished = false
                while (true) {
                    // Once picked up, consume before the child list sees a large first move.
                    // Otherwise its scroll detector can steal the gesture on that very frame.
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

internal fun Modifier.checklistViewport(state: ChecklistDragState): Modifier =
    onGloballyPositioned { state.viewport = it.boundsInRoot() }

/** Card bounds decide the destination; the rows inside make room where the item would land. */
internal fun Modifier.checklistTarget(todoId: String): Modifier = composed {
    val state = LocalChecklistDrag.current ?: return@composed this
    DisposableEffect(state, todoId) { onDispose { state.cards.remove(todoId) } }
    onGloballyPositioned { state.cards[todoId] = it.boundsInRoot() }
}

/**
 * [items] of [todoId] as they would stand if the held item were let go now: gone from the card
 * it left, and in at the drop, where its row shows as an empty slot. The other rows slide out of
 * its way ([slideToPlace]), the way todo cards trade places.
 */
internal fun ChecklistDragState?.preview(todoId: String, items: List<ChecklistItem>): List<ChecklistItem> {
    val held = this?.item ?: return items
    val drop = drop ?: return items
    val rest = items.filter { it.id != held.id }
    if (drop.todoId != todoId) return rest
    val at = drop.beforeId?.let { b -> rest.indexOfFirst { it.id == b } }?.takeIf { it >= 0 } ?: rest.size
    return rest.toMutableList().apply { add(at, held) }
}

/**
 * Glides a row from where it was placed to where it is placed now, so rows making room for a
 * dragged item slide rather than jump. Outer modifiers still see the new place at once: the
 * drag reads rows from there.
 */
internal fun Modifier.slideToPlace(): Modifier = composed {
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()
    var target by remember { mutableStateOf<IntOffset?>(null) }
    val anim = remember { Animatable(IntOffset.Zero, IntOffset.VectorConverter) }
    onPlaced { c ->
        val at = c.positionInParent().round()
        val was = target
        target = at
        if (was != null && was != at && !reducedMotion) {
            // Start from where the row is drawn now, so a slide interrupted mid-way stays smooth.
            val from = anim.value + (was - at)
            scope.launch {
                anim.snapTo(from)
                anim.animateTo(
                    IntOffset.Zero,
                    spring(
                        dampingRatio = 0.88f,
                        stiffness = Spring.StiffnessMediumLow,
                        visibilityThreshold = IntOffset.VisibilityThreshold,
                    ),
                )
            }
        }
    }.offset { anim.value }
}

internal fun Modifier.checklistRow(item: ChecklistItem, handle: Boolean = true): Modifier = composed {
    val state = LocalChecklistDrag.current ?: return@composed this
    val color = MaterialTheme.colorScheme.primary
    val held = state.item?.id == item.id
    DisposableEffect(state, item.id) { onDispose { state.rows.remove(item.id); state.handles.remove(item.id) } }
    onGloballyPositioned {
        state.rows[item.id] = it.boundsInRoot()
        if (handle) state.handles[item.id] = it.boundsInRoot()
    }.drawWithContent {
        if (!held) {
            drawContent()
            return@drawWithContent
        }
        // The held item's slot, where it will land: a dashed outline over a faint tint.
        val inset = 1.dp.toPx()
        drawRoundRect(
            color.copy(alpha = 0.08f),
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2, size.height - inset * 2),
            cornerRadius = CornerRadius(10.dp.toPx()),
        )
        drawRoundRect(
            color.copy(alpha = 0.55f),
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2, size.height - inset * 2),
            cornerRadius = CornerRadius(10.dp.toPx()),
            style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
        )
    }
}

internal fun Modifier.checklistHandle(id: String): Modifier = composed {
    val state = LocalChecklistDrag.current ?: return@composed this
    onGloballyPositioned { state.handles[id] = it.boundsInRoot() }
}

/**
 * The held checklist item, lifted off the list under the finger on a clean Liquid Glass surface,
 * wearing its authentic [CheckNodeShape] (or morphing into a [CheckSquircleShape] todo emblem when
 * poised to extract into a standalone todo).
 */
@Composable
internal fun ChecklistDragPreview(state: ChecklistDragState) {
    val activeItem = state.item
    val snap = if (activeItem == null) state.settling else null
    val item = activeItem ?: snap?.item ?: return
    val isSettling = snap != null
    val density = LocalDensity.current
    val reducedMotion = rememberReducedMotion()
    val shape = RoundedCornerShape(14.dp)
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
    val extracting = snap?.extracting ?: (state.extract != null)
    val targetTodoId = if (isSettling) null else state.drop?.todoId?.takeIf { it != item.todoId }
    val targetTitle = targetTodoId?.let { state.todoTitles[it]?.take(10) }
    val activeBorder = snap?.activeBorder ?: (extracting || targetTodoId != null)
    val emblemShape = if (extracting) CheckSquircleShape else CheckNodeShape

    val cardTop = if (snap != null) {
        val rootTopLeft = snap.fromRootTopLeft + (snap.toRootTopLeft - snap.fromRootTopLeft) * settleP
        rootTopLeft - state.hostOrigin
    } else {
        state.pointer - state.grab - state.hostOrigin
    }
    val hint = if (isSettling) {
        null
    } else {
        when {
            extracting -> if (state.extract?.indicatorY != null) "松手，在此变成独立待办" else "松手，变成独立待办"
            targetTodoId != null -> if (targetTitle != null) "移入「$targetTitle」" else "移入该待办"
            else -> null
        }
    }
    val topClearancePx = with(density) { 56.dp.toPx() }
    val badgeAboveOffsetPx = with(density) { 30.dp.toPx() }
    val badgeBelowGapPx = with(density) { 6.dp.toPx() }
    val badgeInsetXPx = with(density) { 12.dp.toPx() }

    val surfaceFill = glassStyle.floatFill.copy(alpha = (glassStyle.floatFill.alpha + 0.10f).coerceAtMost(0.97f))
    val borderColor = if (activeBorder) {
        cs.primary.copy(alpha = if (dark) 0.82f else 0.72f)
    } else {
        cs.primary.copy(alpha = if (dark) 0.42f else 0.34f)
    }
    val shadowElev = if (isSettling) {
        16.dp * (1f - settleP * 0.7f)
    } else {
        8.dp + 8.dp * lift.value
    }

    Row(
        Modifier
            .zIndex(10f)
            .then(if (isSettling) Modifier.clearAndSetSemantics {} else Modifier)
            .offset { IntOffset(cardTop.x.roundToInt(), cardTop.y.roundToInt()) }
            .width(with(density) { bounds.width.toDp() })
            .graphicsLayer {
                if (snap != null) {
                    val s = 1.035f + (snap.toScale - 1.035f) * settleP
                    scaleX = s
                    scaleY = s
                    rotationZ = -1.0f * (1f - settleP)
                    alpha = (1f - settleP).coerceIn(0f, 1f)
                } else if (!reducedMotion) {
                    val s = 1f + 0.035f * lift.value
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
                        0f to Color.White.copy(alpha = if (dark) 0.08f else 0.35f),
                        0.5f to Color.Transparent,
                    ),
                )
            }
            .border(if (activeBorder) 1.25.dp else 0.85.dp, borderColor, shape)
            .heightIn(min = with(density) { bounds.height.toDp() })
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val showChecked = item.done && !extracting
        Box(
            Modifier
                .size(if (extracting) 16.dp else 14.5.dp)
                .clip(emblemShape)
                .background(
                    when {
                        showChecked -> cs.primary
                        extracting -> cs.primary.copy(alpha = 0.12f)
                        else -> cs.surfaceContainerHighest.copy(alpha = 0.45f)
                    },
                )
                .border(
                    width = if (showChecked) 0.dp else if (extracting) 1.6.dp else 1.4.dp,
                    color = if (showChecked) Color.Transparent else if (extracting) cs.primary else cs.outline,
                    shape = emblemShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (showChecked) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.onPrimary, modifier = Modifier.size(10.dp))
            }
        }
        Spacer(Modifier.width(11.dp))
        Text(
            item.text,
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textDecoration = if (item.done && !extracting) TextDecoration.LineThrough else null,
        )
    }
    if (hint != null) {
        val badgeY = if (cardTop.y > topClearancePx) {
            cardTop.y - badgeAboveOffsetPx
        } else {
            cardTop.y + bounds.height + badgeBelowGapPx
        }
        val pillShape = RoundedCornerShape(50)
        Text(
            hint,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = cs.onPrimary,
            maxLines = 1,
            modifier = Modifier
                .zIndex(11f)
                .offset { IntOffset((cardTop.x + badgeInsetXPx).roundToInt(), badgeY.roundToInt()) }
                .shadow(6.dp, pillShape, spotColor = cs.primary.copy(alpha = 0.35f))
                .clip(pillShape)
                .background(cs.primary)
                .border(0.65.dp, Color.White.copy(alpha = if (dark) 0.22f else 0.34f), pillShape)
                .padding(horizontal = 11.dp, vertical = 3.5.dp),
        )
    }
}

/**
 * Insertion line drawn in the host overlay between todo cards (or above the first / below the last)
 * when a dragged checklist item is poised to extract into a standalone todo at that slot.
 */
@Composable
internal fun ChecklistExtractIndicator(state: ChecklistDragState) {
    if (state.item == null) return
    val target = state.extract ?: return
    val rawY = target.indicatorY ?: return
    val viewport = state.viewport
    if (viewport != null && rawY !in (viewport.top - 12f)..(viewport.bottom + 12f)) return
    val widthPx = (target.indicatorRight - target.indicatorLeft).coerceAtLeast(0f)
    if (widthPx <= 0f) return
    val relX = target.indicatorLeft - state.hostOrigin.x
    val relY = rawY - state.hostOrigin.y
    val reducedMotion = rememberReducedMotion()
    val animY = remember { Animatable(relY) }
    LaunchedEffect(relY, reducedMotion) {
        if (reducedMotion) animY.snapTo(relY)
        else animY.animateTo(relY, Motion.snappy())
    }
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val dotSize = 8.dp
    val halfDotPx = with(density) { (dotSize / 2).toPx() }
    Row(
        Modifier
            .zIndex(9f)
            .offset { IntOffset(relX.roundToInt(), (animY.value - halfDotPx).roundToInt()) }
            .width(with(density) { widthPx.toDp() }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(dotSize)
                .clip(CircleShape)
                .background(cs.surface)
                .border(2.2.dp, cs.primary, CircleShape),
        )
        Box(
            Modifier
                .weight(1f)
                .height(2.5.dp)
                .clip(RoundedCornerShape(50))
                .background(cs.primary),
        )
    }
}
