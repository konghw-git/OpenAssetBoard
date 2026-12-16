package com.assetboard.ui.notes

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.data.NoteTopic
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.UndoEvent
import com.assetboard.ui.components.UndoMessages
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.flow.Flow

/** How many topics before the sheet offers a search field. */
private const val SEARCH_FROM = 8

/**
 * Every topic in one place, however many there are: a grid of equal cells with their counts, a
 * search once the grid gets long, and a new topic made on the spot. Used to filter the list and to file
 * a note. Keys are [NotesViewModel.ALL], [NotesViewModel.UNSORTED] or a topic id.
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
    var query by rememberSaveable { mutableStateOf("") }
    var naming by rememberSaveable { mutableStateOf<String?>(null) }
    val q = query.trim()
    val matches = if (q.isEmpty()) topics else topics.filter { it.name.contains(q, ignoreCase = true) }
    GlassSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).imePadding().navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(if (topics.isEmpty()) "还没有主题" else "${topics.size} 个主题", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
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
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
            Column(Modifier.weight(1f, fill = false).verticalScrollWithIndicator(rememberScrollState()).padding(top = 14.dp, bottom = 12.dp)) {
                val cells = buildList {
                    if (showAll && q.isEmpty()) add(TopicCellData(NotesViewModel.ALL, "全部", counts?.values?.sum(), cs.primary, null))
                    matches.forEach { t ->
                        val c = AppTheme.extra.group(topics.indexOf(t))
                        add(TopicCellData(t.id, t.name, counts?.let { it[t.id] ?: 0 }, c, c))
                    }
                    if (q.isEmpty()) add(TopicCellData(NotesViewModel.UNSORTED, "未归类", counts?.let { it[null] ?: 0 }, cs.onSurfaceVariant, cs.outline))
                }
                // Rows of equal cells, like a table: a long name is cut short rather than widening its cell.
                BoxWithConstraints {
                    val columns = if (maxWidth >= 520.dp) 4 else 3
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        cells.chunked(columns).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { c -> TopicCell(c, selected == c.key, Modifier.weight(1f)) { onPick(c.key) } }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                if (q.isNotEmpty() && matches.none { it.name.equals(q, ignoreCase = true) }) {
                    Text(
                        if (matches.isEmpty()) "没有叫「$q」的主题" else "没有完全叫「$q」的主题",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(top = 14.dp),
                    )
                }
            }
            OutlinedButton(
                onClick = { naming = q },
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.42f)),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (q.isNotEmpty() && matches.none { it.name.equals(q, ignoreCase = true) }) "新建「$q」" else "新建主题")
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    naming?.let { initial ->
        TopicNameDialog("新建主题", initial, onDismiss = { naming = null }) { name ->
            naming = null
            onCreate(name)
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
    val bg by animateColorAsState(if (selected) c.color else c.color.copy(alpha = 0.08f), tween(220), label = "topicCell")
    val onColor = if (c.color.luminance() > 0.5f) Color(0xFF12201C) else Color.White
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .height(44.dp)
            .pressScale(source)
            .then(if (selected) Modifier.shadow(4.dp, shape, spotColor = c.color) else Modifier)
            .clip(shape)
            .background(bg)
            .then(if (!selected) Modifier.border(0.75.dp, c.color.copy(alpha = 0.16f), shape) else Modifier)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(start = 10.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (selected) onColor else c.dot ?: c.color))
        Spacer(Modifier.width(7.dp))
        Text(
            c.name, style = MaterialTheme.typography.labelLarge, color = if (selected) onColor else cs.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        if (c.count != null) {
            Spacer(Modifier.width(4.dp))
            Text(
                c.count.toString(),
                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                color = if (selected) onColor.copy(alpha = 0.8f) else cs.onSurfaceVariant,
            )
        }
    }
}

/**
 * Bottom sheet for managing note topics: create, rename, move up/down, and undoable delete.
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
    var creating by rememberSaveable { mutableStateOf(false) }
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    val sheetSnackbar = remember { SnackbarHostState() }
    if (undoEvents != null) {
        UndoMessages(undoEvents, sheetSnackbar, onUndo)
    }

    var order by remember(topics) { mutableStateOf(topics) }

    fun move(topicId: String, delta: Int) {
        val index = order.indexOfFirst { it.id == topicId }
        val target = index + delta
        if (index !in order.indices || target !in order.indices) return
        val next = order.toMutableList().apply { add(target, removeAt(index)) }
        order = next
        onReorder(next.map { it.id })
    }

    GlassSheet(onDismissRequest = onDismiss) {
        Box(Modifier.fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .imePadding()
                    .navigationBarsPadding(),
            ) {
                Text("管理主题", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (order.isEmpty()) "还没有主题，新建一个来归类笔记" else "${order.size} 个主题 · 排序、重命名或删除",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScrollWithIndicator(rememberScrollState())
                        .padding(top = 14.dp, bottom = 12.dp),
                ) {
                    if (order.isEmpty()) {
                        Text(
                            "删除主题不会删掉里面的笔记，它们会自动移到未归类。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 12.dp),
                        )
                    } else {
                        SectionCard(contentPadding = PaddingValues(0.dp)) {
                            order.forEachIndexed { index, topic ->
                                if (index > 0) RowDivider(startIndent = 44.dp)
                                val dotColor = AppTheme.extra.group(index)
                                val count = counts[topic.id] ?: 0
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier.size(20.dp).clip(CircleShape).background(dotColor.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(Modifier.size(9.dp).clip(CircleShape).background(dotColor))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            topic.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = cs.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "$count 篇笔记",
                                            style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                                            color = cs.onSurfaceVariant,
                                        )
                                    }
                                    if (order.size > 1) {
                                        IconButton(
                                            onClick = { move(topic.id, -1) },
                                            enabled = index > 0,
                                            modifier = Modifier.size(40.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.KeyboardArrowUp,
                                                contentDescription = "上移 ${topic.name}",
                                                tint = if (index > 0) cs.onSurfaceVariant else cs.onSurfaceVariant.copy(alpha = 0.28f),
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = { move(topic.id, 1) },
                                            enabled = index < order.lastIndex,
                                            modifier = Modifier.size(40.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = "下移 ${topic.name}",
                                                tint = if (index < order.lastIndex) cs.onSurfaceVariant else cs.onSurfaceVariant.copy(alpha = 0.28f),
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { renamingId = topic.id },
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.Edit,
                                            contentDescription = "重命名 ${topic.name}",
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDelete(topic.id) },
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.Delete,
                                            contentDescription = "删除 ${topic.name}",
                                            tint = cs.error,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { creating = true },
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("新建主题")
                }
                Spacer(Modifier.height(12.dp))
            }
            if (undoEvents != null) {
                GlassSnackbarHost(
                    sheetSnackbar,
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp),
                )
            }
        }
    }

    if (creating) {
        TopicNameDialog(
            "新建主题", "",
            onDismiss = { creating = false },
            onSave = { name -> creating = false; onCreate(name) },
        )
    }
    val renaming = renamingId?.let { id -> topics.firstOrNull { it.id == id } }
    if (renaming != null) {
        TopicNameDialog(
            "重命名主题", renaming.name,
            onDismiss = { renamingId = null },
            onSave = { name -> renamingId = null; onRename(renaming.id, name) },
        )
    }
}
