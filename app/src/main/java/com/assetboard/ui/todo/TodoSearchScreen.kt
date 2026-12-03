package com.assetboard.ui.todo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.data.Todo
import com.assetboard.data.TodoData
import com.assetboard.domain.todo.TodoViews
import com.assetboard.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class TodoHit(val todo: Todo, val detail: String?)

internal fun findTodos(data: TodoData, query: String): List<TodoHit> {
    val term = query.trim()
    if (term.isEmpty()) return emptyList()
    return data.todos.asSequence()
        .filter { TodoViews.isOpen(it) || TodoViews.isLogged(it) }
        .mapNotNull { todo ->
            val detail = when {
                todo.title.contains(term, ignoreCase = true) -> null
                todo.notes.contains(term, ignoreCase = true) -> snippet(todo.notes, term)
                else -> data.checklistByTodo[todo.id]?.firstOrNull { it.text.contains(term, ignoreCase = true) }?.text
                    ?: return@mapNotNull null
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
    val snapshot = data
    val hits by key(snapshot, term) {
        produceState<List<TodoHit>?>(null) {
            if (snapshot != null) value = withContext(Dispatchers.Default) { findTodos(snapshot, term) }
        }
    }
    LaunchedEffect(Unit) { if (opened == null) focus.requestFocus() }
    LaunchedEffect(term) { state.scrollToItem(0) }
    GlassScaffold(topBar = {
        TopAppBar(
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
            title = {
                OutlinedTextField(
                    query, { query = it }, singleLine = true,
                    placeholder = { Text("搜索待办") },
                    shape = FieldShape, colors = glassFieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    trailingIcon = if (query.isEmpty()) null else ({
                        IconButton(onClick = { query = ""; focus.requestFocus() }) { Icon(Icons.Default.Close, "清空搜索") }
                    }),
                    modifier = Modifier.fillMaxWidth().padding(end = 12.dp).focusRequester(focus),
                )
            },
            colors = glassBarColors(),
        )
    }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).scrollIndicator(state), state = state,
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                val count = hits?.size
                Text(when {
                    term.isEmpty() -> "搜索标题、备注或检查项"
                    count == null -> "搜索中…"
                    count == 0 -> "没有匹配的待办"
                    else -> "找到 ${count} 项"
                }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(hits.orEmpty(), key = { it.todo.id }) { hit ->
                val todo = hit.todo
                val cs = MaterialTheme.colorScheme
                SectionCard(onClick = { keyboard?.hide(); opened = todo.id }, contentPadding = PaddingValues(14.dp)) {
                    Text(highlight(todo.title, term, cs.primary), style = MaterialTheme.typography.titleMedium)
                    hit.detail?.let { Text(highlight(it, term, cs.primary), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    val context = listOfNotNull(
                        if (TodoViews.isLogged(todo)) "已完成" else "待完成",
                        snapshot?.listById?.get(todo.listId)?.name,
                        todo.planDate,
                    )
                    Text(context.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
            }
        }
    }
    opened?.let { id -> TodoDetailSheet(id, onDismiss = { opened = null }, onOpenTodo = { opened = it }) }
}
