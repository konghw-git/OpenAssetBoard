package com.assetboard.ui.todo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.assetboard.domain.Habit
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.HabitColors
import com.assetboard.ui.components.HabitIcons
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.contrastingInkOn
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.habitColor
import com.assetboard.ui.components.habitIconDescription
import com.assetboard.ui.components.iconVector
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberReorderState
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.reorderableHandle
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.components.tint
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.delay

/** The form open under no row: a habit being added. */
private const val NEW = ""

/**
 * The daily habits, from the battery's 每日 pill: put them in order, rename or restyle one, add
 * one, take one off. A removed habit stays in the days it was part of; a new one counts from
 * today, so neither rewrites what the diary already shows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HabitEditorSheet(habits: List<Habit>, vm: TodoViewModel, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    // The key of the habit whose form is open, NEW for a new one, null for none.
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    val full = habits.size >= Habit.MAX_ACTIVE
    val listState = rememberLazyListState()

    val habitKeys = remember(habits) { habits.map { it.key } }
    val habitByKey = remember(habits) { habits.associateBy { it.key } }
    var orderedKeys by remember(habitKeys) { mutableStateOf(habitKeys) }
    val orderedHabits = remember(orderedKeys, habitByKey) { orderedKeys.mapNotNull { habitByKey[it] } }

    val reorder = rememberReorderState(
        list = listState,
        onMove = { from, to ->
            val a = orderedKeys.indexOf(from)
            val b = orderedKeys.indexOf(to)
            if (a < 0 || b < 0) {
                false
            } else {
                orderedKeys = orderedKeys.toMutableList().apply { add(b, removeAt(a)) }
                true
            }
        },
        onDrop = {
            if (orderedKeys != habitKeys) {
                vm.reorderHabits(orderedKeys)
            }
        },
        onStart = {
            if (open != null) open = null
        },
    )

    LaunchedEffect(open, reducedMotion) {
        val target = open ?: return@LaunchedEffect
        if (target == NEW) {
            val newIdx = orderedHabits.size
            if (reducedMotion) listState.scrollToItem(newIdx)
            else listState.animateScrollToItem(newIdx)
        } else {
            val idx = orderedHabits.indexOfFirst { it.key == target }
            if (idx >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.key == target }) {
                if (reducedMotion) listState.scrollToItem(idx)
                else listState.animateScrollToItem(idx)
            }
        }
    }

    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .imePadding()
                .navigationBarsPadding(),
        ) {
            SheetHeader(
                title = "每日打卡",
                subtitle = "在待办页打勾，长按看打卡标准，日记里留底",
                icon = Icons.Outlined.TaskAlt,
                accent = cs.primary,
                closeDescription = "关闭",
                onClose = dismiss,
                trailing = {
                    Pill("${habits.size}/${Habit.MAX_ACTIVE}", cs.primary)
                },
            )

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .scrollIndicator(listState),
                contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(orderedHabits, key = { _, h -> h.key }) { i, h ->
                    val dragged = reorder.dragging == h.key
                    val lifted = reorder.isLifted(h.key)
                    val itemShape = RoundedCornerShape(16.dp)
                    val cardBg = when {
                        dragged -> cs.surfaceContainerHighest
                        dark -> cs.surfaceContainerHigh.copy(alpha = 0.62f)
                        else -> cs.surfaceContainerLowest
                    }
                    val cardBorder = if (dragged) {
                        cs.primary.copy(alpha = if (dark) 0.65f else 0.55f)
                    } else {
                        cs.outlineVariant.copy(alpha = if (dark) 0.42f else 0.52f)
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .zIndex(if (lifted) 1f else 0f)
                            .graphicsLayer {
                                translationY = reorder.translationOf(h.key)
                                if (dragged && !reducedMotion) {
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                }
                            }
                            .then(if (dragged) Modifier else Modifier.animateItem())
                            .clip(itemShape)
                            .background(cardBg)
                            .border(if (dragged) 1.1.dp else 0.65.dp, cardBorder, itemShape),
                    ) {
                        HabitRow(
                            h = h,
                            open = open == h.key,
                            dragging = dragged,
                            canUp = i > 0,
                            canDown = i < orderedHabits.lastIndex,
                            onOpen = {
                                if (!reorder.ownsClick(h.key)) {
                                    open = if (open == h.key) null else h.key
                                }
                            },
                            onMove = { by ->
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                val keys = orderedHabits.map { it.key }.toMutableList()
                                val nextIdx = (i + by).coerceIn(0, keys.lastIndex)
                                if (nextIdx != i) {
                                    keys.add(nextIdx, keys.removeAt(i))
                                    orderedKeys = keys
                                    vm.reorderHabits(keys)
                                }
                            },
                            handleModifier = Modifier.reorderableHandle(reorder, h.key),
                        )
                        AnimatedVisibility(
                            visible = open == h.key,
                            enter = if (reducedMotion) EnterTransition.None else expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                            exit = if (reducedMotion) ExitTransition.None else shrinkVertically(Motion.soft()) + fadeOut(tween(Motion.SHORT)),
                        ) {
                            Box(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp)) {
                                HabitForm(
                                    initial = h,
                                    taken = orderedHabits.map { it.color },
                                    onSave = { label, icon, color, rubric ->
                                        vm.updateHabit(h.key, label, icon, color, rubric) { open = null }
                                    },
                                    onCancel = { open = null },
                                    onRemove = if (orderedHabits.size > 1) ({ removing = h.key }) else null,
                                )
                            }
                        }
                    }
                }
                item(key = "__new_habit__") {
                    AnimatedVisibility(
                        visible = open == NEW,
                        enter = if (reducedMotion) EnterTransition.None else expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = if (reducedMotion) ExitTransition.None else shrinkVertically(Motion.soft()) + fadeOut(tween(Motion.SHORT)),
                    ) {
                        HabitForm(
                            initial = null,
                            taken = orderedHabits.map { it.color },
                            onSave = { label, icon, color, rubric ->
                                vm.addHabit(label, icon, color, rubric) { open = null }
                            },
                            onCancel = { open = null },
                            onRemove = null,
                        )
                    }
                }
            }

            if (open != NEW) {
                val addSource = remember { MutableInteractionSource() }
                OutlinedButton(
                    onClick = { open = NEW },
                    enabled = !full,
                    interactionSource = addSource,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, if (!full) cs.primary.copy(alpha = 0.45f) else cs.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .pressScale(addSource, 0.97f),
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (full) "最多 ${Habit.MAX_ACTIVE} 项" else "添加打卡",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Text(
                "新加的从今天算起；移除的不再打卡，过去的日记里仍留着它的记录。",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp, bottom = 14.dp),
            )
        }
    }

    removing?.let { k ->
        val h = habits.firstOrNull { it.key == k }
        if (h == null) {
            removing = null
        } else {
            ConfirmDialog(
                title = "移除「${h.label}」？",
                text = "从今天起不再打这一项。过去的日记里，它的记录照旧保留。",
                confirmLabel = "移除",
                destructive = true,
                onConfirm = {
                    removing = null
                    vm.removeHabit(k) { open = null }
                },
                onDismiss = { removing = null },
            )
        }
    }
}

/** A habit as the battery shows it, with a 48dp drag handle and tactile reorder arrows; tapping opens its inline form. */
@Composable
private fun HabitRow(
    h: Habit,
    open: Boolean,
    dragging: Boolean,
    canUp: Boolean,
    canDown: Boolean,
    onOpen: () -> Unit,
    onMove: (Int) -> Unit,
    handleModifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val tileShape = RoundedCornerShape(11.dp)
    val rowSource = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        if (open) h.tint.copy(alpha = if (dark) 0.12f else 0.065f) else Color.Transparent,
        if (reducedMotion) snap() else tween(Motion.SHORT),
        label = "habitRowBg",
    )
    val chevronAngle by animateFloatAsState(
        if (open) 180f else 0f,
        if (reducedMotion) snap() else Motion.snappy(),
        label = "habitChevron",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .background(bg)
            .clickable(
                interactionSource = rowSource,
                indication = LocalIndication.current,
                onClick = onOpen,
            )
            .heightIn(min = 56.dp)
            .padding(end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .then(handleModifier)
                .semantics { contentDescription = "拖动排序：${h.label}" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.DragHandle,
                contentDescription = null,
                tint = if (dragging) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.62f),
                modifier = Modifier.size(20.dp),
            )
        }
        Box(
            Modifier
                .size(34.dp)
                .clip(tileShape)
                .background(h.tint.copy(alpha = if (dark) 0.22f else 0.14f))
                .border(0.75.dp, h.tint.copy(alpha = if (dark) 0.36f else 0.24f), tileShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(h.iconVector, contentDescription = null, tint = h.tint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                h.label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val conditions = h.conditions
            if (conditions.isNotEmpty()) {
                Text(
                    "${conditions.size} 条标准 · " + conditions.joinToString("；"),
                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HabitMoveButton(
            icon = Icons.Rounded.KeyboardArrowUp,
            description = "上移",
            enabled = canUp,
            onClick = { onMove(-1) },
        )
        HabitMoveButton(
            icon = Icons.Rounded.KeyboardArrowDown,
            description = "下移",
            enabled = canDown,
            onClick = { onMove(1) },
        )
        Icon(
            Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = cs.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.padding(end = 4.dp).size(18.dp).rotate(chevronAngle),
        )
    }
}

@Composable
private fun HabitMoveButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .pressScale(source, 0.90f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = description,
                tint = if (enabled) cs.onSurfaceVariant else cs.onSurfaceVariant.copy(alpha = 0.28f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Name, rubric, icon and color for a habit; [initial] null for a new one. */
@Composable
private fun HabitForm(
    initial: Habit?,
    taken: List<Long>,
    onSave: (String, String, Long, String) -> Unit,
    onCancel: () -> Unit,
    onRemove: (() -> Unit)?,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    var label by rememberSaveable(initial?.key) { mutableStateOf(initial?.label.orEmpty()) }
    var rubric by rememberSaveable(initial?.key) { mutableStateOf(initial?.rubric.orEmpty()) }
    var icon by rememberSaveable(initial?.key) { mutableStateOf(initial?.icon ?: "book") }
    var color by rememberSaveable(initial?.key) {
        mutableStateOf(initial?.color ?: (HabitColors.firstOrNull { it !in taken } ?: HabitColors.first()))
    }
    val calibratedTint = habitColor(color, dark)
    val selectedInk = contrastingInkOn(calibratedTint)
    val cardShape = RoundedCornerShape(18.dp)
    val focusRequester = remember { FocusRequester() }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    DelayedFocusEffect(focusRequester = focusRequester, enabled = initial == null)
    LaunchedEffect(Unit) {
        delay(if (reducedMotion) 30L else 220L)
        runCatching { bringIntoViewRequester.bringIntoView() }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .clip(cardShape)
            .background(calibratedTint.copy(alpha = if (dark) 0.11f else 0.055f))
            .border(0.85.dp, calibratedTint.copy(alpha = if (dark) 0.34f else 0.24f), cardShape)
            .padding(14.dp),
    ) {
        OutlinedTextField(
            value = label,
            onValueChange = { if (it.length <= Habit.MAX_LABEL) label = it },
            placeholder = { Text("比如：读书 20 分钟") },
            label = { Text(if (initial == null) "新的打卡" else "名字") },
            supportingText = { Text("${label.trim().length}/${Habit.MAX_LABEL}", style = MaterialTheme.typography.bodySmall.merge(NumberStyle)) },
            singleLine = true,
            shape = FieldShape,
            colors = glassFieldColors(),
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
        )
        val kept = Habit.cleanRubric(rubric)
        OutlinedTextField(
            value = rubric,
            onValueChange = { rubric = it },
            label = { Text("打卡标准（可选）") },
            placeholder = { Text("每行一条，做到才算打卡，比如：\n不少于 30 分钟\n心率进入有氧区间") },
            supportingText = {
                Text(
                    "长按电池格时浮出来看，不用一条条勾 · ${kept.length}/${Habit.MAX_RUBRIC}",
                    style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                )
            },
            isError = kept.length > Habit.MAX_RUBRIC,
            minLines = 2,
            maxLines = 5,
            shape = FieldShape,
            colors = glassFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "图标",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(HabitIcons, key = { it.first }) { (name, vector) ->
                val on = name == icon
                val iconShape = RoundedCornerShape(12.dp)
                val iconSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(iconShape)
                        .clickable(
                            interactionSource = iconSource,
                            indication = LocalIndication.current,
                            role = Role.RadioButton,
                        ) { icon = name },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .pressScale(iconSource, 0.91f)
                            .clip(iconShape)
                            .background(
                                if (on) calibratedTint
                                else cs.surfaceContainerLowest.copy(alpha = if (dark) 0.55f else 0.90f),
                            )
                            .border(
                                width = if (on) 0.dp else 0.75.dp,
                                color = if (on) Color.Transparent else cs.outlineVariant,
                                shape = iconShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            vector,
                            contentDescription = habitIconDescription(name),
                            tint = if (on) selectedInk else cs.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        Text(
            "颜色",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            items(HabitColors, key = { it }) { c ->
                val on = c == color
                val swatch = habitColor(c, dark)
                val swatchInk = contrastingInkOn(swatch)
                val colorSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = colorSource,
                            indication = LocalIndication.current,
                            role = Role.RadioButton,
                        ) { color = c },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(if (on) 36.dp else 30.dp)
                            .pressScale(colorSource, 0.90f)
                            .clip(CircleShape)
                            .then(
                                if (on) Modifier.border(2.dp, swatch, CircleShape).padding(3.dp)
                                else Modifier,
                            )
                            .clip(CircleShape)
                            .background(swatch),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "已选",
                                tint = swatchInk,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
        val pillShape = RoundedCornerShape(50)
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onRemove != null) {
                val removeSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .pressScale(removeSource, 0.95f)
                        .clip(pillShape)
                        .background(cs.error.copy(alpha = if (dark) 0.16f else 0.08f))
                        .border(0.65.dp, cs.error.copy(alpha = 0.35f), pillShape)
                        .clickable(
                            interactionSource = removeSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = onRemove,
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("移除", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.error)
                }
            }
            Spacer(Modifier.weight(1f))
            val cancelSource = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .pressScale(cancelSource, 0.95f)
                    .clip(pillShape)
                    .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                    .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                    .clickable(
                        interactionSource = cancelSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onCancel,
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("取消", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
            }

            val saveSource = remember { MutableInteractionSource() }
            Button(
                onClick = { onSave(label, icon, color, rubric) },
                enabled = label.isNotBlank() && kept.length <= Habit.MAX_RUBRIC,
                interactionSource = saveSource,
                shape = pillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.primary,
                    contentColor = cs.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale(saveSource, 0.95f),
            ) {
                Text(
                    if (initial == null) "添加" else "保存",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
