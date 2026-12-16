package com.assetboard.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.domain.Dates
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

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
    val cs = MaterialTheme.colorScheme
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
    val hasRange = from != null && to != null
    GlassScaffold(topBar = {
        EntrySearchBar(title, query, { query = it }, focus, onBack, actions = {
            HeaderAction(
                Icons.Outlined.DateRange,
                dateLabel,
                onClick = { keyboard?.hide(); rangePicker = true },
                tint = if (hasRange) cs.primary else cs.onSurface,
            )
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (hasRange) {
                Row(
                    Modifier
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(cs.primaryContainer.copy(alpha = 0.78f))
                        .border(0.75.dp, cs.primary.copy(alpha = 0.35f), RoundedCornerShape(50))
                        .clickable(role = Role.Button) { from = null; to = null }
                        .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Outlined.DateRange, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(15.dp))
                    Text(
                        "$dateLabel · $from 至 $to",
                        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                        color = cs.onPrimaryContainer,
                        fontWeight = FontWeight.Medium,
                    )
                    Icon(Icons.Default.Close, "清除日期范围", tint = cs.onPrimaryContainer, modifier = Modifier.size(15.dp))
                }
            }
            if (term.isNotEmpty() && rows == null) {
                Text("搜索中…", Modifier.padding(horizontal = 20.dp, vertical = 14.dp), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            } else LazyColumn(
                Modifier.fillMaxSize().scrollIndicator(list), state = list,
                contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val visible = rows.orEmpty().take(limit)
                val more = rows != null && rows.size > limit
                if (term.isEmpty() || visible.isEmpty()) {
                    item {
                        val message = if (term.isEmpty()) prompt else "没有找到「$term」"
                        SearchEmptyState(
                            icon = if (term.isEmpty()) Icons.Outlined.Search else Icons.Outlined.SearchOff,
                            message = message,
                        )
                    }
                } else {
                    item {
                        val message = if (more) "已显示 " + countLabel(visible.size) else countLabel(visible.size)
                        Text(
                            message,
                            style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
                items(visible, key = rowKey) { entry ->
                    row(entry, term) {
                        focusManager.clearFocus()
                        keyboard?.hide()
                        selectedId = rowKey(entry)
                    }
                }
                if (more) item {
                    OutlinedButton(
                        onClick = { limit += RESULTS_PER_PAGE },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 44.dp),
                    ) { Text("加载更多") }
                }
            }
        }
    }
}

/** Calm centered illustrated state for blank or zero-result searches. */
@Composable
internal fun SearchEmptyState(icon: androidx.compose.ui.graphics.vector.ImageVector, message: String) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(cs.primary.copy(alpha = 0.08f))
                .border(0.75.dp, cs.primary.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(50.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = cs.primary, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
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
    val cs = MaterialTheme.colorScheme
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    val pillShape = RoundedCornerShape(50)
    val borderColor by animateColorAsState(
        if (focused) cs.primary.copy(alpha = 0.55f) else Color.Transparent,
        tween(160),
        label = "searchFocusBorder",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 6.dp, end = 10.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack)
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .glass(pillShape, glass, elevation = 4.dp)
                .clip(pillShape)
                .border(1.2.dp, borderColor, pillShape)
                .padding(start = 14.dp, end = if (query.isEmpty()) 14.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Search,
                contentDescription = null,
                tint = if (focused) cs.primary else cs.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f).padding(vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurfaceVariant.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface),
                    cursorBrush = SolidColor(cs.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                        .onFocusChanged { focused = it.isFocused },
                )
            }
            if (query.isNotEmpty()) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            onQueryChange("")
                            focus.requestFocus()
                            keyboard?.show()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Close, "清空搜索", tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
        }
        actions()
    }
}
