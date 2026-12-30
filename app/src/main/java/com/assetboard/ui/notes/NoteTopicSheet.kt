package com.assetboard.ui.notes

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.assetboard.data.NoteRepository
import com.assetboard.data.NoteTopic
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.UndoEvent
import com.assetboard.ui.components.UndoMessages
import com.assetboard.ui.components.contrastingInkOn
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberReorderState
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.reorderable
import com.assetboard.ui.components.reorderableHandle
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.flow.Flow

/** How many topics before the sheet offers a search field. */
private const val SEARCH_FROM = 8

/**
 * Every topic in one place, however many there are: a grid of equal cells with their counts, a
 * search once the grid gets long, and a new topic made on the spot without stacking a second modal
 * dialog over the sheet. Keys are [NotesViewModel.ALL], [NotesViewModel.UNSORTED] or a topic id.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicSheet(
    title: String,
    topics: List<NoteTopic>,
    counts: Map<String?, Int>?,
    selected: String,
    showAll: Boolean,
    onPick: (String) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotion()
    var query by rememberSaveable { mutableStateOf("") }
    var naming by rememberSaveable { mutableStateOf<String?>(null) }
    val q = query.trim()
    val matches = if (q.isEmpty()) topics else topics.filter { it.name.contains(q, ignoreCase = true) }

    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        BackHandler(naming != null) { naming = null }

        AnimatedContent(
            targetState = naming,
            transitionSpec = {
                val transform = if (reducedMotion) {
                    fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                } else {
                    val forward = targetState != null
                    (slideInHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(Motion.SHORT))) togetherWith
                        (slideOutHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(120)))
                }
                transform using SizeTransform(clip = false, sizeAnimationSpec = { _, _ -> Motion.soft() })
            },
            label = "topicSheetContent",
        ) { activeNaming ->
            if (activeNaming != null) {
                InlineTopicNamePage(
                    title = "新建主题",
                    initial = activeNaming,
                    onCancel = { naming = null },
                    onClose = dismiss,
                    onSave = { name ->
                        runAfterHide {
                            naming = null
                            onCreate(name)
                        }
                    },
                )
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 14.dp)
                        .imePadding()
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SheetHeader(
                        title = title,
                        subtitle = if (topics.isEmpty()) "还没有主题" else "${topics.size} 个主题",
                        icon = Icons.AutoMirrored.Outlined.Label,
                        accent = cs.primary,
                        closeDescription = "关闭",
                        onClose = dismiss,
                    )
                    if (topics.size > SEARCH_FROM) {
                        OutlinedTextField(
                            query, { query = it },
                            placeholder = { Text("找主题") },
                            leadingIcon = { Icon(Icons.Outlined.Search, null) },
                            trailingIcon = if (query.isEmpty()) null else ({
                                IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "清空", modifier = Modifier.size(18.dp)) }
                            }),
                            singleLine = true,
                            shape = RoundedCornerShape(50),
                            colors = glassFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Column(
                        Modifier
                            .weight(1f, fill = false)
                            .verticalScrollWithIndicator(rememberScrollState()),
                    ) {
                        val cells = buildList {
                            if (showAll && q.isEmpty()) add(TopicCellData(NotesViewModel.ALL, "全部", counts?.values?.sum(), cs.primary, null))
                            matches.forEach { t ->
                                val c = AppTheme.extra.group(topics.indexOf(t))
                                add(TopicCellData(t.id, t.name, counts?.let { it[t.id] ?: 0 }, c, c))
                            }
                            if (q.isEmpty()) add(TopicCellData(NotesViewModel.UNSORTED, "未归类", counts?.let { it[null] ?: 0 }, cs.onSurfaceVariant, cs.outline))
                        }
                        BoxWithConstraints {
                            val columns = if (maxWidth >= 520.dp) 4 else 3
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                cells.chunked(columns).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { c ->
                                            TopicCell(c, selected == c.key, Modifier.weight(1f)) {
                                                runAfterHide { onPick(c.key) }
                                            }
                                        }
                                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                        if (q.isNotEmpty() && matches.none { it.name.equals(q, ignoreCase = true) }) {
                            Text(
                                if (matches.isEmpty()) "没有叫「$q」的主题" else "没有完全叫「$q」的主题",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(top = 14.dp),
                            )
                        }
                    }
                    val createSource = remember { MutableInteractionSource() }
                    OutlinedButton(
                        onClick = { naming = q },
                        interactionSource = createSource,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(0.9.dp, cs.primary.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .pressScale(createSource, 0.97f),
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (q.isNotEmpty() && matches.none { it.name.equals(q, ignoreCase = true) }) "新建「$q」" else "新建主题")
                    }
                }
            }
        }
    }
}

/** One cell of the topic grid: what it picks, its name, count and colours. */
private class TopicCellData(val key: String, val name: String, val count: Int?, val color: Color, val dot: Color?)

/**
 * A topic in the sheet's grid: its colour dot and name on the left, the count at the right edge,
 * so every count lines up down the column; picked, it fills with the colour.
 */
@Composable
private fun TopicCell(c: TopicCellData, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) c.color else c.color.copy(alpha = 0.08f), tween(Motion.SHORT), label = "topicCell")
    val onColor = contrastingInkOn(c.color)
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .heightIn(min = 48.dp)
            .pressScale(source, 0.95f)
            .then(if (selected) Modifier.shadow(4.dp, shape, spotColor = c.color) else Modifier)
            .clip(shape)
            .background(bg)
            .then(if (!selected) Modifier.border(0.75.dp, c.color.copy(alpha = 0.18f), shape) else Modifier)
            .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick)
            .padding(start = 10.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (selected) onColor else c.dot ?: c.color))
        Spacer(Modifier.width(7.dp))
        Text(
            c.name,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) onColor else cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (c.count != null) {
            Spacer(Modifier.width(4.dp))
            Text(
                c.count.toString(),
                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                color = if (selected) onColor.copy(alpha = 0.82f) else cs.onSurfaceVariant,
            )
        }
    }
}

/**
 * Bottom sheet for managing note topics: create, rename, move up/down with animated placement,
 * and undoable delete. Create and rename transition smoothly inside the single sheet without double scrims.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicManageSheet(
    topics: List<NoteTopic>,
    counts: Map<String?, Int>,
    onCreate: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onReorder: (List<String>) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
    undoEvents: Flow<UndoEvent>? = null,
    onUndo: (UndoEvent) -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val extra = AppTheme.extra
    val reducedMotion = rememberReducedMotion()
    var creating by rememberSaveable { mutableStateOf(false) }
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    val sheetSnackbar = remember { SnackbarHostState() }
    if (undoEvents != null) {
        UndoMessages(undoEvents, sheetSnackbar, onUndo)
    }

    var order by remember(topics) { mutableStateOf(topics) }
    val colorByTopicId = remember(topics, extra) {
        topics.withIndex().associate { (i, t) -> t.id to extra.group(i) }
    }
    val listState = rememberLazyListState()
    val reorder = rememberReorderState(
        list = listState,
        onMove = { from, to ->
            val i = order.indexOfFirst { it.id == from }
            val j = order.indexOfFirst { it.id == to }
            if (i < 0 || j < 0) {
                false
            } else {
                order = order.toMutableList().apply { add(j, removeAt(i)) }
                true
            }
        },
        onDrop = {
            val newIds = order.map { it.id }
            if (newIds != topics.map { it.id }) {
                onReorder(newIds)
            }
        },
    )

    fun move(topicId: String, delta: Int) {
        val index = order.indexOfFirst { it.id == topicId }
        val target = index + delta
        if (index !in order.indices || target !in order.indices) return
        val next = order.toMutableList().apply { add(target, removeAt(index)) }
        order = next
        onReorder(next.map { it.id })
    }

    val renaming = renamingId?.let { id -> topics.firstOrNull { it.id == id } }
    val editingFormKey = when {
        creating -> "create"
        renaming != null -> "rename:${renaming.id}"
        else -> null
    }

    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        BackHandler(editingFormKey != null) {
            creating = false
            renamingId = null
        }

        Box(Modifier.fillMaxWidth()) {
            AnimatedContent(
                targetState = editingFormKey,
                transitionSpec = {
                    val transform = if (reducedMotion) {
                        fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                    } else {
                        val forward = targetState != null
                        (slideInHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(Motion.SHORT))) togetherWith
                            (slideOutHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(120)))
                    }
                    transform using SizeTransform(clip = false, sizeAnimationSpec = { _, _ -> Motion.soft() })
                },
                label = "topicManageTransition",
            ) { formKey ->
                when {
                    formKey == "create" -> {
                        InlineTopicNamePage(
                            title = "新建主题",
                            initial = "",
                            onCancel = { creating = false },
                            onClose = { creating = false },
                            onSave = { name ->
                                creating = false
                                onCreate(name)
                            },
                        )
                    }
                    formKey != null && renaming != null -> {
                        InlineTopicNamePage(
                            title = "重命名主题",
                            initial = renaming.name,
                            onCancel = { renamingId = null },
                            onClose = { renamingId = null },
                            onSave = { name ->
                                val targetId = renaming.id
                                renamingId = null
                                onRename(targetId, name)
                            },
                        )
                    }
                    else -> {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 14.dp)
                                .imePadding()
                                .navigationBarsPadding(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SheetHeader(
                                title = "管理主题",
                                subtitle = if (order.isEmpty()) "还没有主题，新建一个来归类笔记" else "${order.size} 个主题 · 排序、重命名或删除",
                                icon = Icons.Outlined.Tune,
                                accent = cs.primary,
                                closeDescription = "关闭",
                                onClose = dismiss,
                            )

                            if (order.isEmpty()) {
                                SheetGroupCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 26.dp)) {
                                    Text(
                                        "删除主题不会删掉里面的笔记，它们会自动移到未归类。",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            } else {
                                val canDrag = order.size > 1
                                LazyColumn(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 416.dp)
                                        .scrollIndicator(listState),
                                    state = listState,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    itemsIndexed(order, key = { _, t -> t.id }) { index, topic ->
                                        val dotColor = colorByTopicId[topic.id] ?: extra.group(index)
                                        val count = counts[topic.id] ?: 0
                                        val isDragging = reorder.dragging == topic.id
                                        val lifted = reorder.isLifted(topic.id)
                                        val cardShape = RoundedCornerShape(16.dp)
                                        val cardBg = if (dark) cs.surfaceContainerHigh.copy(alpha = 0.65f) else cs.surfaceContainerLowest
                                        val cardBorder = if (isDragging) dotColor else cs.outlineVariant.copy(alpha = if (dark) 0.42f else 0.55f)
                                        val badgeShape = RoundedCornerShape(9.dp)
                                        Surface(
                                            shape = cardShape,
                                            color = cardBg,
                                            border = BorderStroke(if (isDragging) 1.dp else 0.65.dp, cardBorder),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .zIndex(if (lifted) 2f else 0f)
                                                .animateItem(
                                                    fadeInSpec = null,
                                                    fadeOutSpec = null,
                                                    placementSpec = if (lifted || reducedMotion) null else Motion.soft(),
                                                )
                                                .graphicsLayer {
                                                    translationY = reorder.translationOf(topic.id)
                                                    val s = if (isDragging) 1.02f else 1f
                                                    scaleX = s
                                                    scaleY = s
                                                }
                                                .then(if (lifted) Modifier.shadow(10.dp, cardShape) else Modifier)
                                                .reorderable(reorder, topic.id, enabled = canDrag),
                                        ) {
                                            Column(Modifier.fillMaxWidth()) {
                                                Row(
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 50.dp)
                                                        .padding(
                                                            start = 14.dp,
                                                            end = if (canDrag) 4.dp else 14.dp,
                                                            top = 4.dp,
                                                            bottom = 2.dp,
                                                        ),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Box(
                                                        Modifier
                                                            .size(28.dp)
                                                            .clip(badgeShape)
                                                            .background(dotColor.copy(alpha = if (dark) 0.22f else 0.14f))
                                                            .border(0.65.dp, dotColor.copy(alpha = if (dark) 0.36f else 0.24f), badgeShape),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(
                                                            Icons.AutoMirrored.Outlined.Label,
                                                            contentDescription = null,
                                                            tint = dotColor,
                                                            modifier = Modifier.size(15.dp),
                                                        )
                                                    }
                                                    Spacer(Modifier.width(10.dp))
                                                    Text(
                                                        topic.name,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = cs.onSurface,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        "$count 篇笔记",
                                                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                                        fontWeight = FontWeight.Medium,
                                                        color = dotColor,
                                                        maxLines = 1,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(50))
                                                            .background(dotColor.copy(alpha = if (dark) 0.18f else 0.10f))
                                                            .border(0.5.dp, dotColor.copy(alpha = 0.28f), RoundedCornerShape(50))
                                                            .padding(horizontal = 9.dp, vertical = 3.dp),
                                                    )
                                                    if (canDrag) {
                                                        Box(
                                                            Modifier
                                                                .size(48.dp)
                                                                .reorderableHandle(reorder, topic.id, enabled = canDrag)
                                                                .semantics { contentDescription = "拖动排序 ${topic.name}" },
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Icon(
                                                                Icons.Outlined.DragHandle,
                                                                contentDescription = null,
                                                                tint = if (isDragging) dotColor else cs.onSurfaceVariant.copy(alpha = 0.68f),
                                                                modifier = Modifier.size(20.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                                RowDivider(startIndent = 14.dp)
                                                Row(
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    TopicManageIconAction(
                                                        icon = Icons.Rounded.KeyboardArrowUp,
                                                        description = "上移 ${topic.name}",
                                                        enabled = index > 0,
                                                        onClick = { move(topic.id, -1) },
                                                    )
                                                    TopicManageIconAction(
                                                        icon = Icons.Rounded.KeyboardArrowDown,
                                                        description = "下移 ${topic.name}",
                                                        enabled = index < order.lastIndex,
                                                        onClick = { move(topic.id, 1) },
                                                    )
                                                    TopicManageIconAction(
                                                        icon = Icons.Outlined.Edit,
                                                        description = "重命名 ${topic.name}",
                                                        enabled = true,
                                                        onClick = { renamingId = topic.id },
                                                    )
                                                    Spacer(Modifier.weight(1f))
                                                    Box(
                                                        Modifier
                                                            .padding(horizontal = 4.dp)
                                                            .width(0.75.dp)
                                                            .height(18.dp)
                                                            .background(cs.outlineVariant.copy(alpha = 0.48f)),
                                                    )
                                                    TopicManageIconAction(
                                                        icon = Icons.Outlined.Delete,
                                                        description = "删除 ${topic.name}",
                                                        tint = cs.error,
                                                        enabled = true,
                                                        onClick = { onDelete(topic.id) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            val newSource = remember { MutableInteractionSource() }
                            OutlinedButton(
                                onClick = { creating = true },
                                interactionSource = newSource,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(0.9.dp, cs.primary.copy(alpha = 0.42f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .pressScale(newSource, 0.97f),
                            ) {
                                Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("新建主题", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
            if (undoEvents != null) {
                GlassSnackbarHost(
                    sheetSnackbar,
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun InlineTopicNamePage(
    title: String,
    initial: String,
    onCancel: () -> Unit,
    onClose: () -> Unit,
    onSave: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var name by rememberSaveable(title, initial) { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    DelayedFocusEffect(focus)

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .padding(bottom = 14.dp)
            .imePadding()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SheetHeader(
            title = title,
            subtitle = "最多 ${NoteRepository.TOPIC_NAME_MAX} 个字，同级主题名不重复",
            icon = Icons.AutoMirrored.Outlined.Label,
            accent = cs.primary,
            closeDescription = "关闭",
            onClose = onClose,
        )
        SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(NoteRepository.TOPIC_NAME_MAX) },
                label = { Text("主题名") },
                placeholder = { Text("比如 投资、健身、读书") },
                trailingIcon = if (name.isNotEmpty()) {
                    {
                        IconButton(onClick = { name = "" }) {
                            Icon(Icons.Default.Close, "清空", modifier = Modifier.size(18.dp))
                        }
                    }
                } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (name.isNotBlank()) onSave(name)
                }),
                shape = FieldShape,
                colors = glassFieldColors(),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val cancelSource = remember { MutableInteractionSource() }
            val pillShape = RoundedCornerShape(50)
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .pressScale(cancelSource, 0.96f)
                    .clip(pillShape)
                    .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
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
                Text(
                    "取消",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                )
            }
            val saveSource = remember { MutableInteractionSource() }
            Button(
                onClick = { if (name.isNotBlank()) onSave(name) },
                enabled = name.isNotBlank(),
                interactionSource = saveSource,
                shape = pillShape,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1.15f)
                    .heightIn(min = 48.dp)
                    .pressScale(saveSource, 0.96f),
            ) {
                Text(
                    "保存",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun TopicManageIconAction(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit,
) {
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
        Icon(
            icon,
            contentDescription = description,
            tint = if (enabled) tint else tint.copy(alpha = 0.28f),
            modifier = Modifier
                .size(19.dp)
                .then(if (enabled) Modifier.pressScale(source, 0.90f) else Modifier),
        )
    }
}
