package com.assetboard.ui.components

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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Full-text search over local entries. Changing the term drops the preceding term's rows immediately. */
@Composable
internal fun <T> EntrySearch(
    title: String,
    prompt: String,
    countLabel: (Int) -> String,
    search: suspend (String) -> List<T>,
    rowKey: (T) -> String,
    onBack: () -> Unit,
    row: @Composable (T, String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val term = query.trim()
    val hits by key(term) {
        produceState<List<T>?>(null) {
            if (term.isNotEmpty()) {
                delay(200)
                value = search(term)
            }
        }
    }
    val focus = remember { FocusRequester() }
    val list = rememberLazyListState()
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(term) { list.scrollToItem(0) }
    GlassScaffold(topBar = {
        EntrySearchBar(title, query, { query = it }, focus, onBack)
    }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).scrollIndicator(list), state = list,
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                val count = hits?.size
                val message = when {
                    term.isEmpty() -> prompt
                    count == null -> "搜索中…"
                    count == 0 -> "没有找到「$term」"
                    else -> countLabel(count)
                }
                Text(message, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(hits.orEmpty(), key = rowKey) { entry -> row(entry, term) }
        }
    }
}

@Composable
internal fun EntrySearchBar(
    title: String,
    query: String,
    onQueryChange: (String) -> Unit,
    focus: FocusRequester,
    onBack: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    TopAppBar(
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
        title = {
            OutlinedTextField(
                query, onQueryChange, singleLine = true, placeholder = { Text(title) },
                shape = FieldShape, colors = glassFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                trailingIcon = if (query.isEmpty()) null else ({
                    IconButton(onClick = { onQueryChange(""); focus.requestFocus(); keyboard?.show() }) {
                        Icon(Icons.Default.Close, "清空搜索")
                    }
                }),
                modifier = Modifier.fillMaxWidth().padding(end = 12.dp).focusRequester(focus),
            )
        },
        colors = glassBarColors(),
    )
}
