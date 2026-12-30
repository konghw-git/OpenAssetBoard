package com.assetboard.ui.todo

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.data.Todo
import com.assetboard.data.TodoData
import com.assetboard.data.TodoKind
import com.assetboard.domain.todo.DateBadge
import com.assetboard.domain.todo.TodoViews
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.EntrySearchBar
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.LocalBackdrop
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SearchEmptyState
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.notes.multiHighlight
import com.assetboard.ui.notes.multiSnippet
import com.assetboard.ui.notes.queryTerms
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class TodoHit(val todo: Todo, val detail: String?)

internal enum class TodoSearchDateScope(val label: String) {
    ALL("全部"),
    OVERDUE("已超期"),
    TODAY("今天"),
    UPCOMING_7("未来 7 天"),
    PAST_30("过去 30 天"),
    CUSTOM("自定义区间"),
}

internal fun findTodos(data: TodoData, query: String): List<TodoHit> {
    if (queryTerms(query).isEmpty()) return emptyList()
    return filterTodos(
        data = data,
        query = query,
        scope = TodoSearchDateScope.ALL,
        today = null,
        customStart = null,
        customEnd = null,
    )
}

internal fun filterTodos(
    data: TodoData,
    query: String,
    scope: TodoSearchDateScope,
    today: LocalDate?,
    customStart: LocalDate?,
    customEnd: LocalDate?,
): List<TodoHit> {
    val terms = queryTerms(query)
    val hasCustom = scope == TodoSearchDateScope.CUSTOM && (customStart != null || customEnd != null)
    val hasDateFilter = scope != TodoSearchDateScope.ALL && (scope != TodoSearchDateScope.CUSTOM || hasCustom)
    if (terms.isEmpty() && !hasDateFilter) return emptyList()

    fun matchesDate(todo: Todo): Boolean {
        if (!hasDateFilter || today == null) return true
        val plan = TodoViews.parse(todo.planDate)
        val dl = TodoViews.parse(todo.deadline)
        val doneDate = todo.completedAt?.let { TodoViews.localDate(it) }
        fun inRange(d: LocalDate?, from: LocalDate?, to: LocalDate?): Boolean {
            if (d == null) return false
            if (from != null && d.isBefore(from)) return false
            if (to != null && d.isAfter(to)) return false
            return true
        }
        return when (scope) {
            TodoSearchDateScope.ALL -> true
            TodoSearchDateScope.OVERDUE -> TodoViews.isOpen(todo) && TodoViews.isOverdue(todo, today)
            TodoSearchDateScope.TODAY -> TodoViews.inToday(todo, today) || doneDate == today
            TodoSearchDateScope.UPCOMING_7 -> {
                val end = today.plusDays(7)
                inRange(plan, today, end) || inRange(dl, today, end)
            }
            TodoSearchDateScope.PAST_30 -> {
                val start = today.minusDays(30)
                inRange(plan, start, today) || inRange(dl, start, today) || inRange(doneDate, start, today)
            }
            TodoSearchDateScope.CUSTOM -> {
                inRange(plan, customStart, customEnd) ||
                    inRange(dl, customStart, customEnd) ||
                    inRange(doneDate, customStart, customEnd)
            }
        }
    }

    return data.todos.asSequence()
        .filter { (TodoViews.isOpen(it) || TodoViews.isLogged(it)) && matchesDate(it) }
        .mapNotNull { todo ->
            if (terms.isEmpty()) {
                val notePreview = todo.notes.trim().lineSequence().firstOrNull { it.isNotBlank() }
                TodoHit(todo, notePreview)
            } else {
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
        }
        .sortedWith(
            compareBy<TodoHit> { !TodoViews.isOpen(it.todo) }
                .thenBy { if (terms.isEmpty()) false else it.detail != null }
                .thenByDescending { it.todo.completedAt ?: it.todo.createdAt }
                .thenBy { it.todo.id },
        )
        .toList()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoSearchScreen(onBack: () -> Unit) {
    val vm = todoViewModel()
    val data by vm.data.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val confirmRecord by vm.confirmRecord.collectAsStateWithLifecycle()
    val today = rememberToday()
    val deadlineNow = rememberDeadlineNow()
    val snackbar = remember { SnackbarHostState() }

    var query by rememberSaveable { mutableStateOf("") }
    var dateScope by rememberSaveable { mutableStateOf(TodoSearchDateScope.ALL) }
    var customStartStr by rememberSaveable { mutableStateOf<String?>(null) }
    var customEndStr by rememberSaveable { mutableStateOf<String?>(null) }
    var rangeSheetOpen by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var autoFocus by rememberSaveable { mutableStateOf(true) }

    val customStart = customStartStr?.let(TodoViews::parse)
    val customEnd = customEndStr?.let(TodoViews::parse)
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val state = rememberLazyListState()
    val term = query.trim()
    val terms = remember(term) { queryTerms(term) }
    val snapshot = data
    val liveLists = remember(snapshot) { snapshot?.lists?.filter { it.archivedAt == null }.orEmpty() }

    val hasActiveDateFilter = dateScope != TodoSearchDateScope.ALL &&
        (dateScope != TodoSearchDateScope.CUSTOM || customStart != null || customEnd != null)

    val hits by key(snapshot, term, dateScope, customStartStr, customEndStr, today) {
        produceState<List<TodoHit>?>(null) {
            if (snapshot != null) {
                value = withContext(Dispatchers.Default) {
                    filterTodos(
                        data = snapshot,
                        query = term,
                        scope = dateScope,
                        today = today,
                        customStart = customStart,
                        customEnd = customEnd,
                    )
                }
            }
        }
    }

    ErrorDialog(error) { vm.error.value = null }
    TodoSnackbars(vm, snackbar)
    DelayedFocusEffect(
        focusRequester = focus,
        enabled = autoFocus && opened == null && query.isEmpty(),
        onFocused = { autoFocus = false },
    )
    LaunchedEffect(term, dateScope, customStartStr, customEndStr) { state.scrollToItem(0) }

    GlassScaffold(
        topBar = {
            Column(Modifier.fillMaxWidth()) {
                EntrySearchBar("搜索待办", query, { query = it }, focus, onBack)
                DateScopeFilterBar(
                    today = today,
                    selected = dateScope,
                    customStart = customStart,
                    customEnd = customEnd,
                    onSelect = { picked ->
                        if (picked == TodoSearchDateScope.CUSTOM) {
                            rangeSheetOpen = true
                        } else {
                            dateScope = if (dateScope == picked && picked != TodoSearchDateScope.ALL) {
                                TodoSearchDateScope.ALL
                            } else {
                                picked
                            }
                        }
                    },
                )
            }
        },
        snackbarHost = {
            GlassSnackbarHost(snackbar, Modifier.navigationBarsPadding(), LocalBackdrop.current)
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).scrollIndicator(state),
            state = state,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val count = hits?.size
            val waitingInput = terms.isEmpty() && !hasActiveDateFilter
            if (waitingInput || count == 0) {
                item {
                    SearchEmptyState(
                        icon = if (waitingInput) Icons.Outlined.Search else Icons.Outlined.SearchOff,
                        message = if (waitingInput) "搜索标题、备注、检查项，或按上方日期筛选" else "没有匹配的待办",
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
                val done = !TodoViews.isOpen(todo)
                val endedRepeat = todo.kind == TodoKind.REPEAT_SOURCE && todo.repeatEndedAt != null
                val canToggle = todo.kind == TodoKind.COMPLETION || !endedRepeat
                val checklistItems = snapshot?.checklistByTodo?.get(todo.id).orEmpty()
                val checklistProgress = if (checklistItems.isNotEmpty()) {
                    checklistItems.count { it.done }.toFloat() / checklistItems.size
                } else {
                    null
                }
                val listIdx = liveLists.indexOfFirst { it.id == todo.listId }
                val listName = snapshot?.listById?.get(todo.listId)?.name
                val listColor = if (listIdx >= 0) AppTheme.extra.group(listIdx) else null

                SectionCard(
                    onClick = {
                        keyboard?.hide()
                        opened = todo.id
                    },
                    contentPadding = PaddingValues(start = 4.dp, end = 14.dp, top = 8.dp, bottom = 12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        CheckCircle(
                            checked = done,
                            important = todo.important,
                            label = todo.title,
                            onToggle = { vm.toggle(todo) },
                            repeat = todo.kind == TodoKind.REPEAT_SOURCE,
                            enabled = canToggle,
                            hasReminder = !done && todo.remindTime != null,
                            strongRemind = todo.strongRemind,
                            checklistProgress = checklistProgress,
                        )
                        Column(
                            Modifier.weight(1f).padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                if (terms.isNotEmpty()) multiHighlight(todo.title, terms, cs.primary)
                                else androidx.compose.ui.text.AnnotatedString(todo.title),
                                style = todoTitleStyle.copy(
                                    textDecoration = if (done) TextDecoration.LineThrough else null,
                                ),
                                color = if (done) cs.onSurfaceVariant else cs.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            hit.detail?.let { detailText ->
                                Text(
                                    if (terms.isNotEmpty()) multiHighlight(detailText, terms, cs.primary)
                                    else androidx.compose.ui.text.AnnotatedString(detailText),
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
                                if (checklistItems.isNotEmpty()) {
                                    Pill(
                                        "${checklistItems.count { it.done }}/${checklistItems.size}",
                                        cs.onSurfaceVariant,
                                    )
                                }
                                TodoViews.parse(todo.planDate)?.let { plan ->
                                    val overdueDays = if (!done && plan.isBefore(today)) {
                                        ChronoUnit.DAYS.between(plan, today)
                                    } else {
                                        0L
                                    }
                                    val planText = if (overdueDays > 0) {
                                        "已过 $overdueDays 天"
                                    } else {
                                        TodoViews.shortDate(plan, today)
                                    }
                                    val planTone = when {
                                        overdueDays > 0 -> badgeColor(DateBadge.Tone.WARN)
                                        !done && plan == today -> cs.primary
                                        else -> cs.onSurfaceVariant
                                    }
                                    Row(
                                        Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(planTone.copy(alpha = 0.10f))
                                            .padding(horizontal = 7.dp, vertical = 2.5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Outlined.CalendarToday,
                                            contentDescription = null,
                                            tint = planTone,
                                            modifier = Modifier.size(11.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            planText,
                                            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                            color = planTone,
                                            fontWeight = if (overdueDays > 0 || (!done && plan == today)) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                TodoViews.parse(todo.deadline)?.let { dl ->
                                    val dlBadge = TodoViews.deadlineBadge(dl, today, deadlineNow)
                                    val dlColor = if (done) cs.onSurfaceVariant else badgeColor(dlBadge.tone)
                                    Row(
                                        Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(dlColor.copy(alpha = 0.10f))
                                            .padding(horizontal = 7.dp, vertical = 2.5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Outlined.Event,
                                            contentDescription = null,
                                            tint = dlColor,
                                            modifier = Modifier.size(11.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            dlBadge.text,
                                            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                            color = dlColor,
                                            fontWeight = if (!done && dlBadge.tone == DateBadge.Tone.ALERT) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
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

    if (rangeSheetOpen) {
        SearchDateRangeSheet(
            today = today,
            initialStart = customStart,
            initialEnd = customEnd,
            onDismiss = { rangeSheetOpen = false },
            onClear = {
                customStartStr = null
                customEndStr = null
                if (dateScope == TodoSearchDateScope.CUSTOM) dateScope = TodoSearchDateScope.ALL
                rangeSheetOpen = false
            },
            onApply = { start, end ->
                customStartStr = start?.toString()
                customEndStr = end?.toString()
                dateScope = if (start == null && end == null) TodoSearchDateScope.ALL else TodoSearchDateScope.CUSTOM
                rangeSheetOpen = false
            },
        )
    }

    confirmRecord?.let {
        ConfirmDialog(
            title = "无法还原重复待办",
            text = "这条重复待办之后已经改过、完成了下一期、在回收站里或已被永久删除。撤销只会删除这条完成记录，不会让它变回未完成。",
            confirmLabel = "删除记录",
            destructive = true,
            onConfirm = vm::confirmDeleteRecord,
            onDismiss = { vm.confirmRecord.value = null },
        )
    }

    opened?.let { id ->
        TodoDetailSheet(id, onDismiss = { opened = null }, onOpenTodo = { opened = it })
    }
}

@Composable
private fun DateScopeFilterBar(
    today: LocalDate,
    selected: TodoSearchDateScope,
    customStart: LocalDate?,
    customEnd: LocalDate?,
    onSelect: (TodoSearchDateScope) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val customLabel = remember(customStart, customEnd, today) {
        when {
            customStart != null && customEnd != null ->
                "${TodoViews.shortDate(customStart, today)} – ${TodoViews.shortDate(customEnd, today)}"
            customStart != null -> "${TodoViews.shortDate(customStart, today)} 起"
            customEnd != null -> "至 ${TodoViews.shortDate(customEnd, today)}"
            else -> "选区间…"
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TodoSearchDateScope.entries.forEach { scope ->
            val isCustom = scope == TodoSearchDateScope.CUSTOM
            val label = if (isCustom) customLabel else scope.label
            val tint = if (scope == TodoSearchDateScope.OVERDUE) cs.error else null
            SelectionPill(
                label = label,
                selected = selected == scope,
                icon = if (isCustom) Icons.Outlined.DateRange else null,
                tint = tint,
                tabular = isCustom && (customStart != null || customEnd != null),
                onClick = { onSelect(scope) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchDateRangeSheet(
    today: LocalDate,
    initialStart: LocalDate?,
    initialEnd: LocalDate?,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onApply: (LocalDate?, LocalDate?) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var start by remember { mutableStateOf(initialStart) }
    var end by remember { mutableStateOf(initialEnd) }
    var pickingWhich by remember { mutableStateOf<String?>(null) }
    val invalidOrder = start != null && end != null && end!!.isBefore(start)

    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        val pillShape = RoundedCornerShape(50)

        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "按日期区间筛选",
                subtitle = "匹配计划日、截止日或完成日期落在区间内的待办",
                icon = Icons.Outlined.DateRange,
                accent = cs.primary,
                closeDescription = "关闭",
                onClose = dismiss,
            )

            SheetGroupCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                DateEndpointRow(
                    title = "起始日期",
                    value = start?.let { "${it}（${TodoViews.shortDate(it, today)}）" } ?: "不限起点",
                    active = start != null,
                    onClick = { pickingWhich = "start" },
                    onClear = if (start != null) ({ start = null }) else null,
                )
                RowDivider(startIndent = 16.dp)
                DateEndpointRow(
                    title = "结束日期",
                    value = end?.let { "${it}（${TodoViews.shortDate(it, today)}）" } ?: "不限终点",
                    active = end != null,
                    onClick = { pickingWhich = "end" },
                    onClear = if (end != null) ({ end = null }) else null,
                )
            }

            if (invalidOrder) {
                Text(
                    "结束日期不能早于起始日期",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.error,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (initialStart != null || initialEnd != null || start != null || end != null) {
                    val clearSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .pressScale(clearSource, 0.96f)
                            .clip(pillShape)
                            .background(cs.error.copy(alpha = if (dark) 0.16f else 0.09f))
                            .border(0.75.dp, cs.error.copy(alpha = 0.35f), pillShape)
                            .clickable(
                                interactionSource = clearSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                            ) { runAfterHide { onClear() } }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "清除",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.error,
                        )
                    }
                }

                val cancelSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .pressScale(cancelSource, 0.96f)
                        .clip(pillShape)
                        .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                        .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                        .clickable(
                            interactionSource = cancelSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = dismiss,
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

                val applySource = remember { MutableInteractionSource() }
                Button(
                    onClick = { runAfterHide { onApply(start, end) } },
                    enabled = !invalidOrder,
                    interactionSource = applySource,
                    shape = pillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.15f)
                        .heightIn(min = 48.dp)
                        .pressScale(applySource, 0.96f),
                ) {
                    Text(
                        "应用筛选",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    when (pickingWhich) {
        "start" -> DatePickDialog(
            initial = start ?: today.minusDays(7),
            maxDate = end,
            onDismiss = { pickingWhich = null },
            onPick = {
                start = it
                pickingWhich = null
            },
        )
        "end" -> DatePickDialog(
            initial = end ?: today,
            minDate = start,
            maxDate = null,
            onDismiss = { pickingWhich = null },
            onPick = {
                end = it
                pickingWhich = null
            },
        )
    }
}

@Composable
private fun DateEndpointRow(
    title: String,
    value: String,
    active: Boolean,
    onClick: () -> Unit,
    onClear: (() -> Unit)?,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 54.dp)
            .padding(start = 14.dp, end = if (onClear != null) 8.dp else 14.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.CalendarMonth,
            contentDescription = null,
            tint = if (active) cs.primary else cs.onSurfaceVariant,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                color = if (active) cs.primary else cs.onSurface,
            )
        }
        if (onClear != null) {
            val clearSource = remember { MutableInteractionSource() }
            val pillShape = RoundedCornerShape(50)
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp)
                    .clip(pillShape)
                    .clickable(
                        interactionSource = clearSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onClear,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .pressScale(clearSource, 0.94f)
                        .clip(pillShape)
                        .background(cs.onSurface.copy(alpha = 0.06f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("不限", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}
