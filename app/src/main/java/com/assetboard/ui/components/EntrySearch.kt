package com.assetboard.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalFocusManager
import com.assetboard.domain.Dates
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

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

private const val RESULTS_PER_PAGE = 50

@Composable
internal fun <T> EntrySearch(
    title: String,
    prompt: String,
    countLabel: (Int) -> String,
    dateLabel: String,
    search: (String, LocalDate?, LocalDate?, Int) -> Flow<List<T>>,
    rowKey: (T) -> String,
    onBack: () -> Unit,
    reader: @Composable (T, String, () -> Unit) -> Unit,
    row: @Composable (T, String, () -> Unit) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf<String?>(null) }
    var to by rememberSaveable { mutableStateOf<String?>(null) }
    var rangePicker by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var autoFocus by rememberSaveable { mutableStateOf(true) }
    val term = query.trim()
    var limit by rememberSaveable(term, from, to) { mutableIntStateOf(RESULTS_PER_PAGE) }
    val list = key(term, from, to) { rememberLazyListState() }
    val hits by key(term, from, to) {
        produceState<List<T>?>(null, limit) {
            if (term.isEmpty()) return@produceState
            if (value == null) delay(200)
            search(term, from?.let(LocalDate::parse), to?.let(LocalDate::parse), limit + 1)
                .collect { value = it }
        }
    }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val rows = hits
    val selected = selectedId?.let { id -> rows?.firstOrNull { rowKey(it) == id } }
    if (selected != null) {
        val close = { selectedId = null }
        BackHandler(onBack = close)
        key(rowKey(selected)) { reader(selected, term, close) }
        return
    }
    LaunchedEffect(selectedId, rows) {
        if (rows != null && selectedId != null && selected == null) selectedId = null
    }
    LaunchedEffect(Unit) {
        if (autoFocus) {
            focus.requestFocus()
            autoFocus = false
        }
    }
    if (rangePicker) {
        val range = rememberDateRangePickerState(
            initialSelectedStartDateMillis = from?.let { Dates.dateToPicker(LocalDate.parse(it)) },
            initialSelectedEndDateMillis = to?.let { Dates.dateToPicker(LocalDate.parse(it)) },
        )
        DatePickerDialog(onDismissRequest = { rangePicker = false }, confirmButton = {
            TextButton(enabled = range.selectedEndDateMillis != null, onClick = {
                from = range.selectedStartDateMillis?.let { Dates.pickerToDate(it).toString() }
                to = range.selectedEndDateMillis?.let { Dates.pickerToDate(it).toString() }
                rangePicker = false
            }) { Text("应用") }
        }, dismissButton = { TextButton(onClick = { rangePicker = false }) { Text("取消") } }) {
            DateRangePicker(state = range, title = { Text(dateLabel, Modifier.padding(16.dp)) }, modifier = Modifier.weight(1f, fill = false))
        }
    }
    GlassScaffold(topBar = {
        EntrySearchBar(title, query, { query = it }, focus, onBack, actions = {
            IconButton(onClick = { keyboard?.hide(); rangePicker = true }) {
                Icon(Icons.Outlined.DateRange, dateLabel)
            }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (from != null && to != null) {
                TextButton(onClick = { from = null; to = null }) {
                    Text("$dateLabel · $from 至 $to")
                    Icon(Icons.Default.Close, "清除日期范围")
                }
            }
            if (term.isNotEmpty() && rows == null) {
                Text("搜索中…", Modifier.padding(16.dp), style = MaterialTheme.typography.labelLarge)
            } else LazyColumn(
                Modifier.fillMaxSize().scrollIndicator(list), state = list,
                contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val visible = rows.orEmpty().take(limit)
                val more = rows != null && rows.size > limit
                item {
                    val message = when {
                        term.isEmpty() -> prompt
                        visible.isEmpty() -> "没有找到「$term」"
                        more -> "已显示 " + countLabel(visible.size)
                        else -> countLabel(visible.size)
                    }
                    Text(message, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(visible, key = rowKey) { entry ->
                    row(entry, term) {
                        focusManager.clearFocus()
                        keyboard?.hide()
                        selectedId = rowKey(entry)
                    }
                }
                if (more) item {
                    TextButton(onClick = { limit += RESULTS_PER_PAGE }, modifier = Modifier.fillMaxWidth()) { Text("加载更多") }
                }
            }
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
    actions: @Composable RowScope.() -> Unit = {},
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
        actions = actions,
        colors = glassBarColors(),
    )
}
