package com.assetboard.ui.todo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.data.Todo
import com.assetboard.data.TodoData
import com.assetboard.domain.todo.TodoViews
import com.assetboard.ui.components.EntrySearchBar
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.SearchEmptyState
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.notes.multiHighlight
import com.assetboard.ui.notes.multiSnippet
import com.assetboard.ui.notes.queryTerms
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class TodoHit(val todo: Todo, val detail: String?)

internal fun findTodos(data: TodoData, query: String): List<TodoHit> {
    val terms = queryTerms(query)
    if (terms.isEmpty()) return emptyList()
    return data.todos.asSequence()
        .filter { TodoViews.isOpen(it) || TodoViews.isLogged(it) }
        .mapNotNull { todo ->
            val items = data.checklistByTodo[todo.id].orEmpty()
            for (t in terms) {
                val inTitle = todo.title.contains(t, ignoreCase = true)
                val inNotes = todo.notes.contains(t, ignoreCase = true)
                val inItems = items.any { it.text.contains(t, ignoreCase = true) }
                if (!inTitle && !inNotes && !inItems) return@mapNotNull null
            }
            val titleCoversAll = terms.all { todo.title.contains(it, ignoreCase = true) }
            val detail = when {
                titleCoversAll -> null
                terms.any { todo.notes.contains(it, ignoreCase = true) } -> multiSnippet(todo.notes, terms)
                else -> items.firstOrNull { item -> terms.any { item.text.contains(it, ignoreCase = true) } }?.text
            }
            TodoHit(todo, detail)
        }
        .sortedWith(compareBy<TodoHit> { !TodoViews.isOpen(it.todo) }
            .thenBy { it.detail != null }
            .thenByDescending { it.todo.completedAt ?: it.todo.createdAt }
            .thenBy { it.todo.id })
        .toList()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoSearchScreen(onBack: () -> Unit) {
    val data by todoViewModel().data.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val state = rememberLazyListState()
    val term = query.trim()
    val terms = remember(term) { queryTerms(term) }
    val snapshot = data
    val liveLists = remember(snapshot) { snapshot?.lists?.filter { it.archivedAt == null }.orEmpty() }
    val hits by key(snapshot, term) {
        produceState<List<TodoHit>?>(null) {
            if (snapshot != null) value = withContext(Dispatchers.Default) { findTodos(snapshot, term) }
        }
    }
    LaunchedEffect(Unit) { if (opened == null) focus.requestFocus() }
    LaunchedEffect(term) { state.scrollToItem(0) }
    GlassScaffold(topBar = {
        EntrySearchBar("搜索待办", query, { query = it }, focus, onBack)
    }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).scrollIndicator(state), state = state,
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val count = hits?.size
            if (term.isEmpty() || count == 0) {
                item {
                    SearchEmptyState(
                        icon = if (term.isEmpty()) Icons.Outlined.Search else Icons.Outlined.SearchOff,
                        message = if (term.isEmpty()) "搜索标题、备注或检查项" else "没有匹配的待办",
                    )
                }
            } else {
                item {
                    Text(
                        if (count == null) "搜索中…" else "找到 $count 项",
                        style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
            items(hits.orEmpty(), key = { it.todo.id }) { hit ->
                val todo = hit.todo
                val cs = MaterialTheme.colorScheme
                val done = TodoViews.isLogged(todo)
                val listIdx = liveLists.indexOfFirst { it.id == todo.listId }
                val listName = snapshot?.listById?.get(todo.listId)?.name
                val listColor = if (listIdx >= 0) AppTheme.extra.group(listIdx) else null
                SectionCard(onClick = { keyboard?.hide(); opened = todo.id }, contentPadding = PaddingValues(14.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 2.dp), contentAlignment = Alignment.Center) {
                            when {
                                done -> Box(
                                    Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(cs.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Check, null, tint = cs.onPrimary, modifier = Modifier.size(13.dp))
                                }
                                todo.important -> Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                                    Box(
                                        Modifier
                                            .size(13.dp)
                                            .graphicsLayer { rotationZ = 45f }
                                            .clip(RoundedCornerShape(3.5.dp))
                                            .background(cs.error.copy(alpha = 0.14f))
                                            .border(1.5.dp, cs.error, RoundedCornerShape(3.5.dp)),
                                    )
                                }
                                else -> Box(
                                    Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(cs.surfaceContainerHighest.copy(alpha = 0.35f))
                                        .border(1.6.dp, cs.outline, RoundedCornerShape(6.dp)),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                multiHighlight(todo.title, terms, cs.primary),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    textDecoration = if (done) TextDecoration.LineThrough else null,
                                ),
                                color = if (done) cs.onSurfaceVariant else cs.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            hit.detail?.let {
                                Text(
                                    multiHighlight(it, terms, cs.primary),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                itemVerticalAlignment = Alignment.CenterVertically,
                            ) {
                                Pill(
                                    if (done) "已完成" else "待完成",
                                    if (done) cs.primary else cs.onSurfaceVariant,
                                )
                                if (listName != null) {
                                    ListTagPill(listName, listColor, maxWidth = 132.dp)
                                }
                                todo.planDate?.let { plan ->
                                    Row(
                                        Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(cs.onSurface.copy(alpha = 0.06f))
                                            .padding(horizontal = 7.dp, vertical = 2.5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Outlined.CalendarToday, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(11.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            plan,
                                            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                            color = cs.onSurfaceVariant,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                                todo.deadline?.let { dl ->
                                    Row(
                                        Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(cs.error.copy(alpha = 0.10f))
                                            .padding(horizontal = 7.dp, vertical = 2.5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Outlined.Event, null, tint = cs.error, modifier = Modifier.size(11.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            dl,
                                            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                            color = cs.error,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    opened?.let { id -> TodoDetailSheet(id, onDismiss = { opened = null }, onOpenTodo = { opened = it }) }
}
