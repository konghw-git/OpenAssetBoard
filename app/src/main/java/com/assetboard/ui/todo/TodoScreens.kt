package com.assetboard.ui.todo

import com.assetboard.domain.todo.Deadline
import com.assetboard.domain.AppClock
import androidx.compose.foundation.gestures.scrollBy

import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.HabitCheckInSheet
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.LocalAmbient
import com.assetboard.ui.components.ReorderState
import com.assetboard.ui.components.CarryBadge
import com.assetboard.ui.components.foldedAway
import com.assetboard.ui.components.rememberReorderState
import com.assetboard.ui.components.reorderableHandle
import com.assetboard.ui.components.stackUnder
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.style.LineBreak
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.outlined.Event
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.OutlinedFlag
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.data.CalendarChoice
import com.assetboard.data.CalendarEvent
import com.assetboard.data.CalendarExporter
import com.assetboard.data.Todo
import com.assetboard.data.TodoData
import com.assetboard.data.TodoKind
import com.assetboard.data.TodoList
import com.assetboard.domain.Dates
import com.assetboard.domain.todo.TodayProgress
import com.assetboard.domain.todo.TodoView
import com.assetboard.domain.todo.ReminderState
import com.assetboard.domain.todo.TodoViews
import com.assetboard.domain.todo.ViewRow
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.OpenRequest
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.Ambient
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.LocalBackdrop
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.PullToCreateBox
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.glassControlSurface
import com.assetboard.ui.components.rememberPullToCreate
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.LocalDust
import com.assetboard.ui.components.dissolvable
import com.assetboard.ui.TabPageBottomInset
import com.assetboard.ui.components.SwipeAction
import com.assetboard.ui.components.SwipeActionsBox
import com.assetboard.ui.components.SwipeGroup
import com.assetboard.ui.components.ambient
import com.assetboard.ui.components.ambientSlice
import com.assetboard.ui.components.backdropSource
import com.assetboard.ui.components.rememberAmbient
import com.assetboard.ui.components.rememberBackdrop
import com.assetboard.ui.components.rememberSwipeGroup
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.ListPickerDialog
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.DeckCard
import com.assetboard.ui.components.CardDeckDialog
import com.assetboard.ui.components.CalendarPickerDialog
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.components.scrollIndicator

/** "inbox" | "today" | "upcoming" | "someday" | "logbook" | "list:<id>" */
object ViewKey {
    fun of(view: TodoView) = view.name.lowercase()
    fun list(id: String) = "list:$id"
    fun view(key: String): TodoView? = TodoView.entries.firstOrNull { it.name.lowercase() == key }
    fun listId(key: String): String? = key.removePrefix("list:").takeIf { key.startsWith("list:") }
}

/** Each smart view's icon and the gradient its card fills with when selected. */
internal class ViewStyle(val icon: ImageVector, val start: Color, val end: Color)

internal val viewStyles = mapOf(
    TodoView.TODAY to ViewStyle(Icons.Outlined.WbSunny, Color(0xFF2F8A73), Color(0xFF1B5246)),
    TodoView.UPCOMING to ViewStyle(Icons.Outlined.CalendarMonth, Color(0xFF6289CF), Color(0xFF3D5C99)),
    TodoView.INBOX to ViewStyle(Icons.Outlined.Inbox, Color(0xFFE2A94A), Color(0xFFC07F25)),
    TodoView.SOMEDAY to ViewStyle(Icons.Outlined.Archive, Color(0xFF9A7FCB), Color(0xFF6C539E)),
    TodoView.LOGBOOK to ViewStyle(Icons.Outlined.TaskAlt, Color(0xFF7F8B98), Color(0xFF55606C)),
)

internal val viewOrder = listOf(TodoView.TODAY, TodoView.UPCOMING, TodoView.INBOX, TodoView.SOMEDAY, TodoView.LOGBOOK)

@Composable
internal fun todoViewModel(): TodoViewModel {
    val container = LocalContainer.current
    return viewModel(key = "todo") { TodoViewModel(container) }
}

/** A list's accent: the group palette, by its place among the lists. */
@Composable
private fun listColor(d: TodoData?, listId: String?): Color? {
    if (d == null || listId == null) return null
    val i = d.lists.filter { it.archivedAt == null }.indexOfFirst { it.id == listId }
    return if (i < 0) null else AppTheme.extra.group(i)
}

// ---------------------------------------------------------------- home

/**
 * The todo tab on one page: smart view cards and list pills on top, the chosen view below, all
 * switched in place. The dial's hub opens the new-todo field right under it, in the page, high
 * enough that the keyboard never covers it; a todo opens as a bottom sheet over the page.
 */
@Composable
fun TodoHomeScreen(
    onSettings: () -> Unit,
    onGuide: () -> Unit,
    request: OpenRequest? = null,
    onRequestHandled: () -> Unit = {},
    initialView: String = ViewKey.of(TodoView.TODAY),
    onSearch: () -> Unit = {},
) {
    val vm = todoViewModel()
    val displaySettings = LocalContainer.current.settings
    val compact by displaySettings.compactTodos.collectAsStateWithLifecycle()
    val data by vm.data.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val confirm by vm.confirmRecord.collectAsStateWithLifecycle()
    val today = rememberToday()
    val snackbar = remember { SnackbarHostState() }
    var selected by rememberSaveable { mutableStateOf(initialView) }
    var composer by rememberSaveable { mutableStateOf(false) }
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var selection by remember(selected) { mutableStateOf(setOf<String>()) }
    // The todo being edited in place; switching views ends the edit, which saves it.
    var editingId by rememberSaveable(selected) { mutableStateOf<String?>(null) }
    // The checklist item the edit began on, when it began with a tap on one rather than the title.
    var editingItem by rememberSaveable(selected) { mutableStateOf<String?>(null) }
    // A todo just gathered from the selection: its edit starts with the title blank, to be named.
    var gatheredId by rememberSaveable(selected) { mutableStateOf<String?>(null) }
    // The lists as a deck of cards.
    var listsOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(selection.isEmpty()) { if (selection.isNotEmpty()) editingId = null }
    var rescheduleFor by remember { mutableStateOf<List<String>?>(null) }
    var moveFor by remember { mutableStateOf<List<String>?>(null) }
    var mergeFor by remember { mutableStateOf<List<String>?>(null) }
    var listDialog by remember { mutableStateOf<String?>(null) }
    // The list the deck's list mode is editing, through the swiped row's button.
    var deckEditId by remember { mutableStateOf<String?>(null) }
    var sectionDialog by remember { mutableStateOf<Pair<String, String>?>(null) } // (section id or "", name)
    val listState = rememberLazyListState()
    // The unfolded layout's side column, where the dial and the field are then.
    val sideState = rememberLazyListState()
    // Which of the two the screen is showing; the side column is the one to scroll on a wide screen.
    val sideColumn = remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val backdrop = rememberBackdrop()
    val ambient = rememberAmbient()
    val swipe = rememberSwipeGroup()
    val dust = LocalDust.current
    // Scrolling closes a row left open by a swipe.
    LaunchedEffect(listState.isScrollInProgress) { if (listState.isScrollInProgress) swipe.closeAll() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    ErrorDialog(error) { vm.error.value = null }
    TodoSnackbars(vm, snackbar)
    fun openComposer() {
        editingId = null
        composer = true
        // Bring the dial back so the field sits just under it (in the side column on a wide screen).
        val st = if (sideColumn.value) sideState else listState
        if (st.firstVisibleItemIndex > DIAL_ITEM) scope.launch { st.animateScrollToItem(DIAL_ITEM) }
    }
    fun closeComposer() {
        focusManager.clearFocus()
        keyboard?.hide()
        composer = false
    }

    LaunchedEffect(request) {
        when (request) {
            OpenRequest.QuickAdd -> openComposer()
            OpenRequest.TodoToday -> selected = ViewKey.of(TodoView.TODAY)
            is OpenRequest.Todo -> detailId = request.id
            else -> return@LaunchedEffect
        }
        onRequestHandled()
    }
    BackHandler(composer) { closeComposer() }
    BackHandler(selection.isNotEmpty()) { selection = emptySet() }

    val d = data
    val advancedToTodayId by vm.advancedToTodayId.collectAsStateWithLifecycle()
    val screenAlive = remember { booleanArrayOf(true) }
    DisposableEffect(vm) {
        screenAlive[0] = true
        onDispose {
            screenAlive[0] = false
            vm.flushAllInlineDrafts()
        }
    }
    LaunchedEffect(d) {
        val live = d ?: return@LaunchedEffect
        fun isAlive(id: String) = live.todoById[id]?.deletedAt == null
        if (editingId != null && !isAlive(editingId!!)) {
            vm.discardInlineDraft(editingId!!)
            editingId = null
            editingItem = null
        }
        if (gatheredId != null && !isAlive(gatheredId!!)) {
            gatheredId = null
        }
        if (selection.isNotEmpty()) {
            val kept = selection.filterTo(LinkedHashSet(), ::isAlive)
            if (kept.size != selection.size) selection = kept
        }
    }
    val view = ViewKey.view(selected)
    val listId = ViewKey.listId(selected)
    val list = listId?.let { d?.listById?.get(it) }?.takeIf { it.archivedAt == null }
    // A deleted or archived list falls back to Today.
    LaunchedEffect(d, listId) { if (d != null && listId != null && list == null) selected = ViewKey.of(TodoView.TODAY) }
    val lines = remember(d, selected, today) { d?.let { buildLines(it, view, listId, today) }.orEmpty() }
    // The order on screen; a drag rearranges it here and saves its band on release.
    var order by remember(lines) { mutableStateOf(lines) }
    // Picking up one of several selected rows carries the others of its band along: they fold
    // away while it moves (taken out of the list, they would end the gesture) and land right
    // after it, in their order, when it is let go.
    var carried by remember(lines) { mutableStateOf(emptyList<Line>()) }
    val reorder = rememberReorderState(
        listState,
        onMove = { from, to ->
            val a = order.indexOfFirst { it.key == from }
            val b = order.indexOfFirst { it.key == to }
            val x = order.getOrNull(a) as? Line.Item
            val ok = x?.band != null && when (val y = order.getOrNull(b)) {
                is Line.Item -> x.band == y.band
                // In a list, a row crosses a section's title into the section on its other side.
                is Line.Header -> x.band == LIST_BAND && y.sectionId != null
                null -> false
            }
            if (ok) order = order.toMutableList().apply { add(b, removeAt(a)) }
            ok
        },
        onDrop = { key ->
            if (carried.isNotEmpty()) {
                val rest = order - carried.toSet()
                val at = rest.indexOfFirst { it.key == key }
                if (at >= 0) order = rest.toMutableList().apply { addAll(at + 1, carried) }
            }
            val goes = listOf(key as String) + carried.map { it.key }
            carried = emptyList()
            if (order == lines) return@rememberReorderState
            val at = order.indexOfFirst { it.key == key }
            val band = (order.getOrNull(at) as? Line.Item)?.band ?: return@rememberReorderState
            val ids = order.filter { it is Line.Item && it.band == band }.map { it.key }
            if (band == LIST_BAND) {
                // The section is the title above the row, or none above the first title.
                val section = order.subList(0, at).lastOrNull { it is Line.Header }?.let { (it as Line.Header).sectionId }
                val changed = goes.filter { id -> d?.todoById?.get(id)?.let { it.sectionId != section } == true }
                if (changed.isNotEmpty()) vm.place(ids, changed, section) else vm.reorder(ids)
            } else {
                vm.reorder(ids)
            }
        },
        // A quick tap on the handle without moving releases any folded selection without writing.
        onHold = { carried = emptyList() },
        onStart = start@{ key ->
            swipe.closeAll()
            // Picking up another row ends an edit in place, which saves it.
            if (editingId != null && editingId != key) editingId = null
            val me = order.firstOrNull { it.key == key } as? Line.Item
            if (me == null || key !in selection || selection.size < 2) return@start
            carried = order.filter { it is Line.Item && it.key != key && it.key in selection && it.band == me.band }
        },
        stickyKey = VIEW_HEADER,
    )
    // The lists in the order on screen; a drag rearranges them here and saves the order on release.
    val shownLists = remember(d) { d?.lists?.filter { it.archivedAt == null }.orEmpty() }
    // Reordering changes positions, not which open todos can receive a checklist item.
    val checklistTargets = remember(lines) {
        lines.mapNotNullTo(mutableSetOf()) { (it as? Line.Item)?.row?.todo?.takeIf(TodoViews::isOpen)?.id }
    }
    val checklistTodoTitles = remember(lines) {
        buildMap {
            for (line in lines) {
                val todo = (line as? Line.Item)?.row?.todo ?: continue
                put(todo.id, todo.title)
            }
        }
    }
    val checklistTodoSections = remember(order) {
        buildMap {
            for (line in order) {
                val item = line as? Line.Item ?: continue
                put(item.row.todo.id, item.sectionId)
            }
        }
    }
    val checklistTodoPlanDates = remember(order) {
        buildMap {
            for (line in order) {
                val item = line as? Line.Item ?: continue
                put(item.row.todo.id, item.planDate)
            }
        }
    }
    val checklistDrag = rememberChecklistDragState(
        d?.checklist.orEmpty(),
        allowed = if (editingId != null || selection.isNotEmpty() || reorder.dragging != null) emptySet()
            else checklistTargets,
        scroll = { listState.scrollBy(it) },
        todoTitles = checklistTodoTitles,
        todoSections = checklistTodoSections,
        todoPlanDates = checklistTodoPlanDates,
        overrideSection = list != null,
        overridePlanDate = view == TodoView.UPCOMING,
        allowBetweenCards = true,
        onStart = { swipe.closeAll() },
        onMove = vm::moveChecklist,
        onExtract = vm::extractChecklistItem,
    )
    val selectionCanMerge = selection.size < 2 || selection.all { id ->
        d?.todoById?.get(id)?.let { it.kind == TodoKind.ORDINARY && it.completedAt == null && it.deletedAt == null } == true
    }
    val mergeTargets = remember(lines) {
        lines.mapNotNullTo(mutableSetOf()) {
            (it as? Line.Item)?.row?.takeIf { r -> !r.done && r.todo.kind != TodoKind.COMPLETION }?.todo?.id
        }
    }
    val mergeSources = remember(lines, editingId, selection, selectionCanMerge) {
        lines.mapNotNullTo(mutableSetOf()) {
            val row = (it as? Line.Item)?.row ?: return@mapNotNullTo null
            val todo = row.todo
            if (!row.done && todo.kind == TodoKind.ORDINARY && todo.id != editingId && (todo.id !in selection || selectionCanMerge)) {
                todo.id
            } else {
                null
            }
        }
    }
    val todoMergeDrag = rememberTodoMergeDragState(
        todos = d?.todos.orEmpty(),
        mergeableSources = if (reorder.dragging != null || checklistDrag.item != null) emptySet() else mergeSources,
        mergeableTargets = if (reorder.dragging != null || checklistDrag.item != null) emptySet() else mergeTargets,
        isBlocked = { reorder.dragging != null || checklistDrag.item != null },
        resolveCarry = { id ->
            if (id in selection && selection.size >= 2) {
                order.mapNotNull { (it as? Line.Item)?.key?.takeIf { k -> k in selection } }
            } else {
                listOf(id)
            }
        },
        scroll = { listState.scrollBy(it) },
        onStart = { id ->
            swipe.closeAll()
            if (editingId != null && editingId != id) editingId = null
        },
        onHold = { id ->
            if (order.any { it.key == id }) selection = selection.toggle(id)
        },
        onMerge = { targetId, ids ->
            selection = emptySet()
            d?.todoById?.get(targetId)?.let { vm.mergeInto(it, ids) }
        },
    )
    if (todoMergeDrag.source != null) checklistDrag.allowed = emptySet()
    var listOrder by remember(shownLists) { mutableStateOf(shownLists) }
    val todayRows = remember(d, today) { d?.let { TodoViews.today(it.todos, today) }.orEmpty() }
    val todayProgress = remember(todayRows, d) { TodoViews.todayProgress(todayRows, d?.checklistByTodo.orEmpty()) }
    val doneToday = todayProgress.todoDone
    // Today as the phone calendar's daily plan: choose a calendar once, then write or update each todo.
    val calendar = LocalContainer.current.calendar
    var calendarChoices by remember { mutableStateOf(emptyList<CalendarChoice>()) }
    var pickingCalendar by remember { mutableStateOf(false) }
    fun calendarDescription(t: Todo): String = CalendarExporter.buildDescription(
        t = t,
        listName = d?.listById?.get(t.listId)?.name,
        checklist = d?.checklistByTodo?.get(t.id).orEmpty(),
    )
    fun writeToday(choice: CalendarChoice) {
        val rows = todayRows.filter { !it.done && !it.todo.someday }
        if (rows.isEmpty()) {
            scope.launch { snackbar.showSnackbar("今天没有待写入日历的待办") }
            return
        }
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                rows.count { row ->
                    val t = row.todo
                    calendar.write(
                        t.id, choice.id,
                        CalendarEvent(
                            title = t.title,
                            description = calendarDescription(t),
                            date = today,
                            time = t.remindTime?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() },
                        ),
                    ) != null
                }
            }
            snackbar.showSnackbar(if (written == rows.size) "已把 $written 条今日日程写入「${choice.name}」" else "写入了 $written/${rows.size} 条，检查日历权限")
        }
    }
    fun exportToday() {
        val choice = calendar.chosen()
        if (choice == null) {
            calendarChoices = calendar.calendars()
            pickingCalendar = true
        } else {
            writeToday(choice)
        }
    }
    val askCalendar = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { grant ->
        if (grant.values.all { it }) exportToday()
        else scope.launch { snackbar.showSnackbar("没有日历权限，无法写入") }
    }
    fun exportToCalendar() {
        if (!calendar.hasPermission()) askCalendar.launch(CalendarExporter.required) else exportToday()
    }
    val dialGone by remember {
        derivedStateOf {
            val st = if (sideColumn.value) sideState else listState
            st.firstVisibleItemIndex > DIAL_ITEM
        }
    }
    val headerScrolled by remember {
        derivedStateOf {
            if (sideColumn.value) {
                listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
            } else {
                listState.firstVisibleItemIndex > STICKY_ITEM ||
                    (listState.firstVisibleItemIndex == STICKY_ITEM && listState.firstVisibleItemScrollOffset > 0)
            }
        }
    }
    // Pulling the list down past its top is the hub's +: it opens the field under the dial. Not
    // while the field is already open (the list just stops), nor while selecting or dragging.
    val pull = rememberPullToCreate(enabled = !composer && selection.isEmpty() && reorder.dragging == null && checklistDrag.item == null && todoMergeDrag.source == null) {
        swipe.closeAll()
        openComposer()
    }
    val habitDay by remember(today) { vm.habitsOn(today) }.collectAsStateWithLifecycle(null)
    val habitStreaks by remember(today) { vm.habitStreaks(today) }.collectAsStateWithLifecycle(emptyMap())
    val habits by vm.activeHabits.collectAsStateWithLifecycle(emptyList())
    var customizing by rememberSaveable { mutableStateOf(false) }
    var checking by rememberSaveable(today) { mutableStateOf(false) }
    if (checking) habitDay?.let { day ->
        HabitCheckInSheet(
            date = today,
            day = day,
            onToggle = { vm.toggleHabit(it, today) },
            onDismiss = { checking = false },
            isToday = true,
            streaks = habitStreaks,
            onToggleSkip = { vm.toggleHabitSkip(it) },
        )
    }
    if (customizing) HabitEditorSheet(habits, vm, onDismiss = { customizing = false })
    val reducedMotion = rememberReducedMotion()
    val dial: @Composable (Modifier, Boolean) -> Unit = { m, stacked ->
        AnimatedContent(
            targetState = compact,
            transitionSpec = {
                if (reducedMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(Motion.MEDIUM)) togetherWith fadeOut(tween(Motion.SHORT))) using
                        SizeTransform(clip = false) { _, _ -> Motion.soft() }
                }
            },
            label = "todoLayoutSwitch",
        ) { isCompact ->
            if (isCompact) {
                Row(
                    m.fillMaxWidth().padding(end = 12.dp, top = 2.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LazyRow(
                        Modifier.weight(1f),
                        contentPadding = PaddingValues(start = 16.dp, end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        items(viewOrder) { destination ->
                            val key = ViewKey.of(destination)
                            SelectionPill(destination.label, selected = selected == key, onClick = { selected = key })
                        }
                    }
                    val cs = MaterialTheme.colorScheme
                    val listsSource = remember { MutableInteractionSource() }
                    val pillShape = RoundedCornerShape(50)
                    val isListSelected = list != null
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .clip(pillShape)
                            .clickable(
                                interactionSource = listsSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                            ) { listsOpen = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            Modifier
                                .height(36.dp)
                                .pressScale(listsSource, 0.94f)
                                .then(
                                    if (isListSelected) {
                                        Modifier
                                            .clip(pillShape)
                                            .background(cs.primary)
                                            .border(0.75.dp, cs.primary.copy(alpha = 0.45f), pillShape)
                                    } else {
                                        Modifier.glassControlSurface(pillShape, glass)
                                    },
                                )
                                .padding(horizontal = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                Icons.Outlined.FormatListBulleted,
                                contentDescription = null,
                                tint = if (isListSelected) cs.onPrimary else cs.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                "清单",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isListSelected) cs.onPrimary else cs.onSurface,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            } else {
                val primary = MaterialTheme.colorScheme.primary
                ViewsAndHabits(
                    d, today, selected, doneToday, todayRows.size, composer, habits, habitDay?.checked.orEmpty(),
                    onSelect = { selected = it },
                    onHub = { if (composer) closeComposer() else openComposer() },
                    onHabit = { vm.toggleHabit(it, today) },
                    onCustomize = { customizing = true },
                    modifier = m,
                    skipped = habitDay?.skipped.orEmpty(),
                    listsCount = listOrder.size,
                    listAccents = listOrder.take(3).map { listColor(d, it.id) ?: primary },
                    activeListAccent = list?.let { listColor(d, it.id) ?: primary },
                    onOpenLists = { listsOpen = true },
                    stacked = stacked,
                )
            }
        }
    }
    val composerField: @Composable () -> Unit = {
        InlineComposer(
            visible = composer,
            lists = d?.lists?.filter { it.archivedAt == null }.orEmpty(),
            defaults = QuickAddDefaults(listId = list?.id, plan = if (view == TodoView.TODAY) today else null, someday = view == TodoView.SOMEDAY),
            onSave = vm::quickAdd,
            onClose = ::closeComposer,
        )
    }

    val ctx = ViewContext(
        data = d, view = view, list = list, today = today, lines = order,
        selection = selection,
        onSelection = { selection = it },
        onOpen = { editingId = null; detailId = it },
        editing = editingId,
        editingItem = editingItem,
        onEdit = { id ->
            swipe.closeAll()
            if (id != null && composer) closeComposer()
            editingId = id
            editingItem = null
            if (id != gatheredId) gatheredId = null
        },
        onEditItem = { todoId, itemId ->
            swipe.closeAll()
            if (composer) closeComposer()
            editingItem = itemId
            editingId = todoId
            if (todoId != gatheredId) gatheredId = null
        },
        gathered = gatheredId,
        onGather = { ids ->
            vm.gather(ids) { id ->
                selection = emptySet()
                if (composer) closeComposer()
                gatheredId = id
                editingId = id
            }
        },
        onUngather = { id ->
            // Ending the edit first: the rows below are movable again once the todo is gone.
            editingId = null
            gatheredId = null
            vm.ungather(id)
        },
        onMerge = { mergeFor = it },
        onDissolve = { ids -> vm.dissolve(ids); selection = emptySet() },
        carried = carried.mapTo(mutableSetOf()) { it.key },
        onReschedule = { rescheduleFor = it },
        onMove = { moveFor = it },
        onListMenu = { listDialog = it },
        onSection = { sectionDialog = it },
        onAdd = if ((compact || dialGone) && !composer) ({ openComposer() }) else null,
        onEmptyCreate = if (!composer) ({ openComposer() }) else null,
        headerScrolled = headerScrolled,
        onDelete = { ids ->
            // On-screen cards turn to dust first; the rest just go.
            scope.launch {
                dust?.dissolve(ids.map(::todoKey))
                vm.delete(ids)
            }
        },
        swipe = swipe,
        reorder = reorder,
        ambient = ambient,
        onExportToday = if (view == TodoView.TODAY) ::exportToCalendar else null,
        keepInlineDraft = { id -> screenAlive[0] && editingId == id },
        advancedToTodayId = advancedToTodayId,
        vm = vm,
    )
    val cs = MaterialTheme.colorScheme

    val title: @Composable () -> Unit = {
        HomeTitle(todayProgress, onSettings, onSearch, compact, onCheckIn = { checking = true }) {
            displaySettings.setBool(displaySettings.compactTodos, !compact)
        }
    }
    // A Surface, so text outside a Scaffold still gets the theme's content color.
    Surface(color = Color.Transparent, modifier = Modifier.fillMaxSize().ambient(ambient)) {
        CompositionLocalProvider(
            LocalAmbient provides ambient,
            LocalBackdrop provides backdrop,
            LocalChecklistDrag provides checklistDrag,
            LocalTodoMergeDrag provides todoMergeDrag,
        ) {
        BoxWithConstraints(Modifier.fillMaxSize().checklistDragHost(checklistDrag).todoMergeDragHost(todoMergeDrag)) {
            val wide = maxWidth >= 600.dp
            SideEffect { sideColumn.value = wide }
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    LazyColumn(
                        Modifier.width(340.dp).fillMaxHeight().statusBarsPadding().scrollIndicator(sideState),
                        state = sideState,
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        item("title") { Box(Modifier.padding(bottom = 6.dp)) { title() } }
                        item("banners") { Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)) { ReminderBanners(vm, onGuide) } }
                        item("views") { Box(Modifier.padding(bottom = 12.dp)) { dial(Modifier, true) } }
                        item("composer") { Box(Modifier.padding(bottom = 4.dp)) { composerField() } }
                    }
                    VerticalDivider(color = cs.outlineVariant)
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        PullToCreateBox(pull, PULL_HINT, PULL_ARMED, Modifier.fillMaxSize().statusBarsPadding(), icon = Icons.Default.Add) {
                            LazyColumn(
                                Modifier
                                    .fillMaxSize()
                                    .backdropSource(backdrop)
                                    .imePadding()
                                    .scrollIndicator(listState)
                                    .checklistViewport(checklistDrag)
                                    .todoMergeViewport(todoMergeDrag),
                                state = listState,
                                contentPadding = PaddingValues(bottom = 32.dp),
                            ) {
                                viewContent(ctx)
                            }
                        }
                        GlassSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).imePadding().padding(bottom = TabPageBottomInset), backdrop)
                    }
                }
            } else {
                val compactToday = compact && view == TodoView.TODAY && todayRows.isNotEmpty()
                PullToCreateBox(pull, PULL_HINT, PULL_ARMED, Modifier.fillMaxSize().statusBarsPadding(), icon = Icons.Default.Add) {
                    // Keep DIAL_ITEM and STICKY_ITEM in step with the item order here.
                    LazyColumn(
                        Modifier
                            .fillMaxSize()
                            .backdropSource(backdrop)
                            .imePadding()
                            .scrollIndicator(listState)
                            .checklistViewport(checklistDrag)
                            .todoMergeViewport(todoMergeDrag),
                        state = listState,
                        contentPadding = PaddingValues(bottom = 32.dp),
                    ) {
                        item("title") { title() }
                        item("banners") { Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 2.dp)) { ReminderBanners(vm, onGuide, showGuideHint = !compactToday) } }
                        item("views") {
                            dial(if (compact) Modifier else Modifier.padding(top = 2.dp, bottom = 4.dp), false)
                        }
                        item("composer") { composerField() }
                        viewContent(ctx)
                    }
                }
                // Over the keyboard, and clear of the floating tab bar: an undo offered while a todo
                // is edited in place stays in reach.
                GlassSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).imePadding().padding(bottom = TabPageBottomInset), backdrop)
            }
            ChecklistExtractIndicator(checklistDrag)
            ChecklistDragPreview(checklistDrag)
            TodoMergeDragPreview(todoMergeDrag)
        }
    }
}

    detailId?.let { id ->
        TodoDetailSheet(id, onDismiss = { detailId = null }, onOpenTodo = { detailId = it })
    }
    rescheduleFor?.let { ids ->
        val anyRepeat = ids.any { id -> d?.todoById?.get(id)?.kind == TodoKind.REPEAT_SOURCE }
        val one = ids.singleOrNull()?.let { d?.todoById?.get(it) }
        RescheduleDialog(
            today, allowSomeday = !anyRepeat, allowClear = !anyRepeat,
            onPick = { date, someday, time -> vm.reschedule(ids, date, someday, time); rescheduleFor = null; selection = emptySet() },
            onDismiss = { rescheduleFor = null },
            current = one?.planDate?.let(TodoViews::parse),
            currentTime = one?.remindTime?.let(java.time.LocalTime::parse),
            batch = one == null,
        )
    }
    moveFor?.let { ids ->
        ListPickerDialog(
            title = "移动到",
            items = listOf<TodoList?>(null) + d?.lists?.filter { it.archivedAt == null }.orEmpty(),
            label = { it?.name ?: "收件箱" },
            onPick = { vm.move(ids, it?.id); moveFor = null; selection = emptySet() },
            onDismiss = { moveFor = null },
        )
    }
    mergeFor?.let { ids ->
        // The open todos of this view, as it orders them, that are not among the ones going in.
        val targets = order.mapNotNull { (it as? Line.Item)?.takeIf { l -> !l.row.done && l.key !in ids }?.row?.todo }
            .filter { it.kind != TodoKind.COMPLETION }
        if (targets.isEmpty()) {
            ConfirmDialog(
                "没有可以并入的待办", "这个视图里除了选中的，没有别的未完成待办。可以先切到它所在的清单或视图再选。", "知道了",
                onConfirm = { mergeFor = null }, onDismiss = { mergeFor = null },
            )
        } else {
            ListPickerDialog(
                title = "并入哪条待办的检查项",
                items = targets,
                label = { it.title },
                subtitle = { t -> d?.checklistByTodo?.get(t.id)?.size?.takeIf { it > 0 }?.let { "已有 $it 个检查项" } },
                onPick = { t -> vm.mergeInto(t, ids); mergeFor = null; selection = emptySet() },
                onDismiss = { mergeFor = null },
            )
        }
    }
    confirm?.let {
        ConfirmDialog(
            title = "无法还原重复待办",
            text = "这条重复待办之后已经改过、完成了下一期、在回收站里或已被永久删除。撤销只会删除这条完成记录，不会让它变回未完成。",
            confirmLabel = "删除记录",
            destructive = true,
            onConfirm = vm::confirmDeleteRecord,
            onDismiss = { vm.confirmRecord.value = null },
        )
    }
    sectionDialog?.let { (id, name) ->
        NameDialog(if (id.isEmpty()) "新建分区" else "重命名分区", name, onDismiss = { sectionDialog = null }) { n ->
            sectionDialog = null
            if (id.isEmpty()) list?.let { vm.createSection(it.id, n) } else vm.renameSection(id, n)
        }
    }
    if (list != null) {
        when (listDialog) {
            "rename" -> ListEditDialog(list, onDismiss = { listDialog = null }) { name, notes, deadline ->
                listDialog = null
                vm.updateList(list.id, name, notes, deadline)
            }
            "archive" -> ConfirmDialog(
                "归档「${list.name}」？", "清单会从上方消失，可以在「日志」里找回。", "归档",
                onConfirm = { listDialog = null; vm.setArchived(list.id, true) }, onDismiss = { listDialog = null },
            )
            "delete" -> ConfirmDialog(
                "删除「${list.name}」？", "清单、其中的分区和待办一起进回收站，30 天内可以恢复。已完成的重复记录留在日志里。", "删除",
                destructive = true,
                onConfirm = { listDialog = null; vm.deleteList(list.id) {} },
                onDismiss = { listDialog = null },
            )
        }
    }
    if (listsOpen) {
        val cs = MaterialTheme.colorScheme
        // Precomputed once per data change: rebuilding the rows here on every recomposition is
        // what made the deck slow to open.
        val now = rememberDeadlineNow()
        val rows = remember(listOrder, d, today, now) { buildListDeckRows(listOrder, d, today, now) }
        val cards = rows.map { r ->
            DeckCard(
                key = ViewKey.list(r.id),
                title = r.name,
                count = r.open,
                countLabel = if (r.open == 0) "没有未完成" else "${r.open} 项未完成",
                accent = listColor(d, r.id) ?: cs.primary,
                footnote = listOfNotNull(r.deadline, if (r.sections > 0) "${r.sections} 个分区" else null).joinToString(" · ").ifEmpty { null },
                // What is still open in the list, so two lists with similar names can be told apart
                // without opening either one.
                preview = r.preview,
                previewEmpty = "清单里没有未完成的待办",
                progress = r.progress,
            )
        }
        CardDeckDialog(
            title = "清单",
            cards = cards,
            selected = selected.takeIf { ViewKey.listId(it) != null },
            onPick = { selected = it; listsOpen = false },
            onDismiss = { listsOpen = false },
            listHint = "点一行打开 · 右滑编辑 · 左滑删除 · 长按拖动排序",
            renameLabel = "编辑",
            onRename = { deckEditId = ViewKey.listId(it) },
            onDelete = { key -> ViewKey.listId(key)?.let { id -> vm.deleteList(id) {} } },
            onReorder = { keys -> vm.reorderLists(keys.mapNotNull(ViewKey::listId)) },
            undoEvents = vm.events,
            onUndo = vm::undo,
            createLabel = "新建清单",
            onCreate = { name ->
                listsOpen = false
                vm.createList(name) { selected = ViewKey.list(it) }
            },
            emptyText = "还没有清单",
        )
        deckEditId?.let { id ->
            val edit = d?.listById?.get(id)
            if (edit != null) {
                ListEditDialog(edit, onDismiss = { deckEditId = null }) { name, notes, deadline ->
                    deckEditId = null
                    vm.updateList(edit.id, name, notes, deadline)
                }
            }
        }
    }
    if (pickingCalendar) {
        CalendarPickerDialog(
            calendarChoices,
            selected = calendar.chosen()?.id,
            onPick = { choice ->
                pickingCalendar = false
                calendar.choose(choice)
                writeToday(choice)
            },
            onDismiss = { pickingCalendar = false },
        )
    }
}

@Composable
private fun HomeTitle(progress: TodayProgress, onSettings: () -> Unit, onSearch: () -> Unit, compact: Boolean, onCheckIn: () -> Unit, toggleLayout: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        TodoArtHeader(
            compact = compact,
            onCheckIn = onCheckIn,
            onToggleLayout = toggleLayout,
            onSearch = onSearch,
            onSettings = onSettings,
        )
        TodayProgressBar(
            progress = progress,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 6.dp),
        )
    }
}

// ---------------------------------------------------------------- view cards

/** The dial's index among the narrow layout's LazyColumn items. */
private const val DIAL_ITEM = 2
/** The sticky view header's index among the narrow layout's LazyColumn items. */
private const val STICKY_ITEM = 4
/** The chosen view's title, pinned to the top while its rows scroll under it. */
private const val VIEW_HEADER = "view-header"
/** The band of a list's open rows, whichever section they are in. */
private const val LIST_BAND = "list"
private const val PULL_HINT = "下拉新建待办"
private const val PULL_ARMED = "松手新建待办"

// ---------------------------------------------------------------- the new-todo field

/**
 * New todos without leaving the page: a card that unfolds under the dial, like the new-list
 * field. It adds to the view on screen and stays open for the next one; Enter on an empty title,
 * the hub or Back closes it. The view's defaults reset it when the view changes.
 */
@Composable
private fun InlineComposer(
    visible: Boolean,
    lists: List<TodoList>,
    defaults: QuickAddDefaults,
    onSave: (com.assetboard.data.TodoDraft, (Boolean) -> Unit) -> Unit,
    onClose: () -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    AnimatedVisibility(
        visible,
        enter = if (reducedMotion) EnterTransition.None else expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
        exit = if (reducedMotion) ExitTransition.None else shrinkVertically(Motion.soft()) + fadeOut(tween(Motion.SHORT)),
    ) {
        val cs = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(22.dp)
        Box(
            Modifier
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .fillMaxWidth()
                .glass(shape, glass, cs.primary.copy(alpha = 0.04f), elevation = 12.dp)
                .clip(shape)
                .border(1.2.dp, cs.primary.copy(alpha = 0.42f), shape),
        ) {
            key(defaults) {
                QuickAddForm(lists, defaults, onSave = onSave, inline = true, onEmptyDone = onClose)
            }
        }
    }
}

// ---------------------------------------------------------------- the chosen view

private sealed interface Line {
    val key: String
    data class Header(override val key: String, val title: String, val sectionId: String? = null) : Line
    /** Rows with the same non-null [band] may trade places by hand. */
    data class Item(
        val row: ViewRow,
        val sectionId: String? = null,
        val band: String? = null,
        val planDate: LocalDate? = null,
    ) : Line {
        override val key get() = row.todo.id
    }
}

/** Everything the view section needs from the page. */
private class ViewContext(
    val data: TodoData?,
    val view: TodoView?,
    val list: TodoList?,
    val today: LocalDate,
    val lines: List<Line>,
    val selection: Set<String>,
    val onSelection: (Set<String>) -> Unit,
    val onOpen: (String) -> Unit,
    /** The todo being edited in place, if any. */
    val editing: String?,
    /** Starts editing a todo in place, or (null) ends the edit, which saves it. */
    val onEdit: (String?) -> Unit,
    /** The checklist item the edit in place began on, if it began with a tap on one. */
    val editingItem: String?,
    /** Starts editing a todo in place from a tap on one of its checklist items, which takes the cursor. */
    val onEditItem: (String, String) -> Unit,
    /** The todo just made from the selection, whose edit starts with a blank title. */
    val gathered: String?,
    /** Makes the selected todos, in the order given, the checklist of a new todo and edits it in place. */
    val onGather: (List<String>) -> Unit,
    /** Takes the todo just gathered apart again, from its editor. */
    val onUngather: (String) -> Unit,
    /** Asks which todo the selected ones, in the order given, should join as checklist items. */
    val onMerge: (List<String>) -> Unit,
    /** Lets the checklists of the selected todos go as todos of their own. */
    val onDissolve: (List<String>) -> Unit,
    /** The selected rows riding along with the one being dragged, folded away meanwhile. */
    val carried: Set<String>,
    val onReschedule: (List<String>) -> Unit,
    val onMove: (List<String>) -> Unit,
    val onListMenu: (String) -> Unit,
    val onSection: (Pair<String, String>) -> Unit,
    /** Set while the dial is scrolled away: a + in the sticky header brings the field back. */
    val onAdd: (() -> Unit)?,
    /** Offered inside an empty non-logbook view so the user can create the first todo directly. */
    val onEmptyCreate: (() -> Unit)?,
    /** True when content has scrolled underneath the sticky [ViewHeader]. */
    val headerScrolled: Boolean,
    val onDelete: (List<String>) -> Unit,
    val swipe: SwipeGroup,
    val reorder: ReorderState,
    val ambient: Ambient,
    /** In 今天: write the day's planned todos into the phone calendar. */
    val onExportToday: (() -> Unit)?,
    val keepInlineDraft: (String) -> Boolean,
    val advancedToTodayId: String?,
    val vm: TodoViewModel,
) {
    val title get() = view?.label ?: list?.name.orEmpty()
}

private fun LazyListScope.viewContent(c: ViewContext) {
    val d = c.data ?: return
    stickyHeader(VIEW_HEADER) { ViewHeader(c) }
    val listId = c.list?.id
    if (c.list != null && (c.list.notes.isNotBlank() || c.list.deadline != null)) {
        item("list-notes-$listId") { ListNotes(c.list, c.today) }
    }
    if (c.view == TodoView.LOGBOOK) archivedLists(d, c.vm)
    val empty = c.lines.none { it is Line.Item } && !(c.view == TodoView.LOGBOOK && d.lists.any { it.archivedAt != null })
    if (empty) {
        item("empty-${c.view}-$listId") {
            EmptyView(
                view = c.view,
                onCreate = if (c.view != TodoView.LOGBOOK) c.onEmptyCreate else null,
                modifier = Modifier.animateItem(),
            )
        }
    }
    itemsIndexed(c.lines, key = { _, it -> it.key }) { index, line ->
        when (line) {
            is Line.Header -> {
                // A section deleted goes in dust like a row; its todos stay, loose.
                val dust = LocalDust.current
                val scope = rememberCoroutineScope()
                HeaderLine(
                    line, Modifier.animateItem().dissolvable(line.key),
                    onRename = { id, name -> c.onSection(id to name) },
                    onDelete = { id -> scope.launch { dust?.dissolve(listOf(line.key)); c.vm.deleteSection(id) } },
                    onMove = c.vm::moveSection,
                )
            }
            is Line.Item -> {
                val t = line.row.todo
                val selecting = c.selection.isNotEmpty()
                val logbook = c.view == TodoView.LOGBOOK
                val editing = c.editing == t.id
                val checklistDrag = LocalChecklistDrag.current
                val checklistMoving = checklistDrag?.item != null
                val todoMergeDrag = LocalTodoMergeDrag.current
                val mergeMoving = todoMergeDrag?.source != null
                // Another row being edited in place does not stop this one moving: the pick-up ends that edit.
                val movable = line.band != null && !editing && !checklistMoving && !mergeMoving
                val selectionCanMerge = c.selection.size < 2 || c.selection.all { id ->
                    d.todoById[id]?.let { it.kind == TodoKind.ORDINARY && it.completedAt == null && it.deletedAt == null } == true
                }
                val mergeSource = !logbook && !line.row.done && !editing && c.reorder.dragging == null && !checklistMoving &&
                    t.kind == TodoKind.ORDINARY && (t.id !in c.selection || selectionCanMerge)
                val dragged = c.reorder.dragging == t.id
                val stack = if (dragged) c.carried.size else 0
                val stackColor = MaterialTheme.colorScheme.primary
                val prev = c.lines.getOrNull(index - 1) as? Line.Item
                val next = c.lines.getOrNull(index + 1) as? Line.Item
                val isFirst = prev == null || prev.row.done != line.row.done || prev.sectionId != line.sectionId
                val isLast = next == null || next.row.done != line.row.done || next.sectionId != line.sectionId
                val itemShape = if (dragged) TodoCardShape else segmentedTodoShape(isFirst, isLast)
                Box(
                    Modifier
                        .then(if (t.id in c.carried) Modifier.foldedAway() else Modifier)
                        .zIndex(if (c.reorder.isLifted(t.id)) 1f else 0f)
                        .graphicsLayer {
                            translationY = c.reorder.translationOf(t.id)
                        }
                        .then(if (dragged) Modifier else Modifier.animateItem())
                        // The rows carried along peek out under the one held, as a little stack.
                        .then(if (stack > 0) Modifier.drawBehind { stackUnder(stack, stackColor, side = 16.dp.toPx(), top = 3.dp.toPx(), corner = 18.dp.toPx()) } else Modifier)
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = if (isFirst) 4.dp else 1.5.dp,
                            bottom = if (isLast) 4.dp else 1.5.dp,
                        ),
                ) {
                    SwipeActionsBox(
                        key = todoKey(t.id),
                        group = c.swipe,
                        shape = itemShape,
                        enabled = !selecting && !logbook && !editing && c.reorder.dragging == null && !checklistMoving && !mergeMoving,
                        actions = todoActions(t, line.row.done, c),
                        full = todoFullSwipe(t, line.row.done, c),
                        onDelete = { c.vm.delete(listOf(t.id)) },
                    ) {
                        val items = d.checklistByTodo[t.id].orEmpty()
                        if (editing) {
                            TodoInlineEditor(
                                t, items,
                                onCommit = { title, lines -> c.vm.saveInline(t.id, title, lines) },
                                onCommitWithNewTicks = { title, lines, doneNew -> c.vm.saveInline(t.id, title, lines, doneNew) },
                                onDone = { if (c.editing == t.id) c.onEdit(null) },
                                blankTitle = c.gathered == t.id,
                                onUndo = if (c.gathered == t.id) ({
                                    c.vm.discardInlineDraft(t.id)
                                    c.onUngather(t.id)
                                }) else null,
                                focusItem = c.editingItem,
                                shape = itemShape,
                                initialDraft = remember(t.id) { c.vm.inlineDraft(t.id) },
                                onDraftChange = { draftTitle, draftItems -> c.vm.updateInlineDraft(t.id, draftTitle, draftItems) },
                                keepDraftOnDispose = { c.keepInlineDraft(t.id) },
                                onToggleItem = c.vm::toggleChecklist,
                                onOpenDetail = { c.onOpen(t.id) },
                            )
                            return@SwipeActionsBox
                        }
                        val showList = listId == null && c.view != TodoView.INBOX
                        val extras = RowExtras(
                            listName = if (showList) t.listId?.let { d.listById[it]?.name } else null,
                            listColor = if (showList) listColor(d, t.listId) else null,
                            checklistDone = items.count { it.done },
                            checklistTotal = items.size,
                        ).let {
                            if (logbook) it.copy(listName = listOfNotNull(Dates.time(t.completedAt!!), t.listId?.let { id -> d.listById[id]?.name }).joinToString(" · ")) else it
                        }
                        Column(Modifier.fillMaxWidth()) {
                            TodoRow(
                                todo = t,
                                done = line.row.done || logbook,
                                today = c.today,
                                extras = extras,
                                onToggle = {
                                    when {
                                        c.reorder.ownsClick(t.id) || todoMergeDrag?.ownsClick(t.id) == true -> {}
                                        selecting -> c.onSelection(c.selection.toggle(t.id))
                                        else -> c.vm.toggle(t)
                                    }
                                },
                                // A tap edits in place; what cannot be edited (done, a record) opens its page.
                                onClick = {
                                    when {
                                        // The lift after a long press that picked the row up (and selected it, held still).
                                        c.reorder.ownsClick(t.id) || todoMergeDrag?.ownsClick(t.id) == true -> {}
                                        selecting -> c.onSelection(c.selection.toggle(t.id))
                                        logbook || line.row.done || t.kind == TodoKind.COMPLETION -> c.onOpen(t.id)
                                        else -> c.onEdit(t.id)
                                    }
                                },
                                // Open ordinary rows handle long-press via todoMergeDrag (hold selects; drag merges directly).
                                onLongClick = if (logbook || line.row.done || mergeSource) null else ({ c.onSelection(c.selection.toggle(t.id)) }),
                                headerModifier = Modifier.todoMergeHandle(t.id, enabled = mergeSource),
                                reorderHandle = if (movable) {
                                    {
                                        TodoDragHandle(
                                            label = t.title,
                                            active = dragged,
                                            modifier = Modifier.reorderableHandle(c.reorder, t.id, enabled = movable),
                                        )
                                    }
                                } else {
                                    null
                                },
                                lifted = dragged,
                                selected = t.id in c.selection,
                                inUpcoming = c.view == TodoView.UPCOMING,
                                checklist = if (logbook) emptyList() else items.sortedBy { it.sortOrder },
                                onToggleItem = if (selecting) null else ({ id -> if (!c.reorder.ownsClick(t.id) && todoMergeDrag?.ownsClick(t.id) != true && checklistDrag?.ownsClick(id) != true) c.vm.toggleChecklist(id) }),
                                onDeleteItem = if (selecting || c.reorder.dragging != null || checklistMoving || mergeMoving) null else c.vm::deleteChecklistItem,
                                // The item's text, like the title, edits in place; the node beside it still ticks.
                                onEditItem = if (selecting || logbook || line.row.done || t.kind == TodoKind.COMPLETION) null
                                    else ({ id -> if (!c.reorder.ownsClick(t.id) && todoMergeDrag?.ownsClick(t.id) != true && checklistDrag?.ownsClick(id) != true) c.onEditItem(t.id, id) }),
                                showTimestamp = !logbook,
                                swipe = c.swipe,
                                shape = itemShape,
                            )
                            if (!selecting && !logbook && !line.row.done && c.advancedToTodayId == t.id && t.kind == TodoKind.REPEAT_SOURCE) {
                                val csRow = MaterialTheme.colorScheme
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 10.dp, top = 4.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        "已补完逾期期次，本条为今日新期次",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = csRow.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "跳过今日期次",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = csRow.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(csRow.primary.copy(alpha = 0.11f))
                                            .clickable { c.vm.skip(t) }
                                            .padding(horizontal = 9.dp, vertical = 3.5.dp),
                                    )
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "忽略提示",
                                        tint = csRow.outline,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .clickable { c.vm.dismissAdvancedTodayHint(t.id) }
                                            .padding(2.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (stack > 0) {
                        CarryBadge("${stack + 1} 条", Modifier.align(Alignment.TopEnd).padding(end = 6.dp))
                    }
                }
            }
        }
    }
}

/** The dust and swipe key of a todo's card. */
private fun todoKey(id: String) = "todo:$id"

/**
 * What a right swipe reveals: the date and the flag. The full editor is the full swipe's
 * ([todoFullSwipe]), the way a full swipe left deletes. Completing is the check box's, a tap away already.
 */
@Composable
private fun todoActions(t: Todo, done: Boolean, c: ViewContext): List<SwipeAction> {
    val cs = MaterialTheme.colorScheme
    if (done) return listOf(SwipeAction("未完成", Icons.AutoMirrored.Outlined.Undo, cs.onSurfaceVariant) { c.vm.toggle(t) })
    return listOf(
        SwipeAction("改期", Icons.Outlined.CalendarMonth, cs.tertiary) { c.onReschedule(listOf(t.id)) },
        if (t.important) SwipeAction("取消重要", Icons.Outlined.OutlinedFlag, cs.secondary) { c.vm.setImportant(t, false) }
        else SwipeAction("重要", Icons.Default.Flag, Color(0xFFD08A2E)) { c.vm.setImportant(t, true) },
    )
}

/** A swipe right all the way opens the full editor; for a done row it is the one action there is. */
@Composable
private fun todoFullSwipe(t: Todo, done: Boolean, c: ViewContext): SwipeAction? =
    if (done) null else SwipeAction("编辑", Icons.Outlined.EditNote, MaterialTheme.colorScheme.primary) { c.onOpen(t.id) }

/** The view's title and actions; becomes the Liquid Glass selection bar while selecting. Sticks to the top. */
@Composable
private fun ViewHeader(c: ViewContext) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    var menu by remember { mutableStateOf(false) }
    val scrollEdgeAlpha by animateFloatAsState(
        if (c.headerScrolled) 1f else 0f,
        if (reducedMotion) snap() else tween(Motion.SHORT),
        label = "viewHeaderEdge",
    )
    val hairlineColor = if (dark) Color.White.copy(alpha = 0.10f) else cs.onSurface.copy(alpha = 0.08f)
    val edgeFadeColor = Color.Black.copy(alpha = if (dark) 0.22f else 0.045f)

    Box(
        Modifier
            .fillMaxWidth()
            .ambientSlice(c.ambient)
            .drawWithContent {
                drawContent()
                if (scrollEdgeAlpha > 0.01f) {
                    val y = size.height
                    drawLine(
                        color = hairlineColor.copy(alpha = hairlineColor.alpha * scrollEdgeAlpha),
                        start = Offset(0f, y - 0.5.dp.toPx()),
                        end = Offset(size.width, y - 0.5.dp.toPx()),
                        strokeWidth = 0.6.dp.toPx(),
                    )
                    val fadeH = 6.dp.toPx()
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(edgeFadeColor.copy(alpha = edgeFadeColor.alpha * scrollEdgeAlpha), Color.Transparent),
                            startY = y,
                            endY = y + fadeH,
                        ),
                        topLeft = Offset(0f, y),
                        size = Size(size.width, fadeH),
                    )
                }
            }
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 5.dp),
    ) {
        AnimatedContent(
            c.selection.isNotEmpty(),
            transitionSpec = {
                if (reducedMotion) EnterTransition.None togetherWith ExitTransition.None
                else fadeIn(tween(160)) togetherWith fadeOut(tween(120))
            },
            label = "header",
        ) { selecting ->
            if (selecting) {
                val barShape = RoundedCornerShape(18.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .glassControlSurface(barShape, glass)
                        .clip(barShape)
                        .drawBehind {
                            drawRect(
                                Brush.horizontalGradient(
                                    listOf(
                                        cs.primary.copy(alpha = if (dark) 0.20f else 0.12f),
                                        cs.primary.copy(alpha = if (dark) 0.08f else 0.04f),
                                    ),
                                ),
                            )
                        }
                        .border(0.75.dp, cs.primary.copy(alpha = if (dark) 0.42f else 0.28f), barShape)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The selection in the order the view shows it.
                    val picked = c.lines.mapNotNull { (it as? Line.Item)?.key?.takeIf(c.selection::contains) }
                    val withChecklist = picked.filter { c.data?.checklistByTodo?.get(it).orEmpty().isNotEmpty() }
                    var more by remember { mutableStateOf(false) }
                    IconButton(onClick = { c.onSelection(emptySet()) }) {
                        Icon(Icons.Default.Close, "取消选择", tint = cs.onSurface)
                    }
                    Text(
                        "已选 ${c.selection.size} 条",
                        style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { c.onReschedule(c.selection.toList()) }) {
                        Icon(Icons.Outlined.EventRepeat, "改期", tint = cs.onSurface)
                    }
                    IconButton(onClick = { c.onMove(c.selection.toList()) }) {
                        Icon(Icons.Outlined.DriveFileMove, "移动", tint = cs.onSurface)
                    }
                    IconButton(onClick = { c.onDelete(c.selection.toList()); c.onSelection(emptySet()) }) {
                        Icon(Icons.Outlined.Delete, "删除", tint = cs.error)
                    }
                    Box {
                        IconButton(onClick = { more = true }) {
                            Icon(Icons.Default.MoreVert, "更多操作", tint = cs.onSurface)
                        }
                        DropdownMenu(more, { more = false }, shape = RoundedCornerShape(18.dp)) {
                            DropdownMenuItem(
                                text = { Text("作为检查项创建新待办") },
                                leadingIcon = { Icon(Icons.Outlined.Checklist, null) },
                                onClick = { more = false; c.onGather(picked) },
                            )
                            DropdownMenuItem(
                                text = { Text("并入已有待办的检查项") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, null) },
                                onClick = { more = false; c.onMerge(picked) },
                            )
                            if (withChecklist.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("解散检查项") },
                                    leadingIcon = { Icon(Icons.Outlined.CallSplit, null) },
                                    onClick = { more = false; c.onDissolve(withChecklist) },
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 46.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedContent(
                        c.title,
                        transitionSpec = {
                            if (reducedMotion) EnterTransition.None togetherWith ExitTransition.None
                            else (slideInVertically { it / 2 } + fadeIn()) togetherWith fadeOut()
                        },
                        label = "title",
                        modifier = Modifier.weight(1f).padding(start = 2.dp),
                    ) { title ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                title,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.3).sp,
                                ),
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            val n = c.lines.count { it is Line.Item && !it.row.done }
                            if (n > 0 && c.view != TodoView.LOGBOOK) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                                        .border(0.6.dp, cs.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(50))
                                        .padding(horizontal = 8.dp, vertical = 2.5.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "$n 项",
                                        style = NumberStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                    if (c.onExportToday != null) {
                        val exportSource = remember { MutableInteractionSource() }
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = exportSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                ) { c.onExportToday.invoke() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .pressScale(exportSource, 0.92f)
                                    .glassControlSurface(RoundedCornerShape(11.dp), glass),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Outlined.EventAvailable,
                                    "把今天的日程写入日历",
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    AnimatedVisibility(
                        c.onAdd != null,
                        enter = if (reducedMotion) EnterTransition.None else scaleIn(Motion.snappy()) + fadeIn(),
                        exit = if (reducedMotion) ExitTransition.None else scaleOut() + fadeOut(),
                    ) {
                        val addSource = remember { MutableInteractionSource() }
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = addSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                ) { c.onAdd?.invoke() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .pressScale(addSource, 0.92f)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(AppTheme.extra.heroEnd, AppTheme.extra.heroStart))),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Add, "新待办", tint = AppTheme.extra.onHero, modifier = Modifier.size(21.dp))
                            }
                        }
                    }
                    if (c.list != null) {
                        Box {
                            val menuSource = remember { MutableInteractionSource() }
                            Box(
                                Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = menuSource,
                                        indication = LocalIndication.current,
                                        role = Role.Button,
                                    ) { menu = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier
                                        .size(34.dp)
                                        .pressScale(menuSource, 0.92f)
                                        .glassControlSurface(RoundedCornerShape(11.dp), glass),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.MoreHoriz, "清单菜单", tint = cs.onSurfaceVariant, modifier = Modifier.size(19.dp))
                                }
                            }
                            DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(18.dp)) {
                                DropdownMenuItem(
                                    text = { Text("新建分区") },
                                    leadingIcon = { Icon(Icons.Default.Add, null) },
                                    onClick = { menu = false; c.onSection("" to "") },
                                )
                                DropdownMenuItem(
                                    text = { Text("编辑清单") },
                                    leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                    onClick = { menu = false; c.onListMenu("rename") },
                                )
                                DropdownMenuItem(
                                    text = { Text("上移") },
                                    leadingIcon = { Icon(Icons.Rounded.KeyboardArrowUp, null) },
                                    onClick = { menu = false; c.vm.moveList(c.list.id, -1) },
                                )
                                DropdownMenuItem(
                                    text = { Text("下移") },
                                    leadingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, null) },
                                    onClick = { menu = false; c.vm.moveList(c.list.id, 1) },
                                )
                                DropdownMenuItem(
                                    text = { Text("归档（已完成）") },
                                    leadingIcon = { Icon(Icons.Outlined.Archive, null) },
                                    onClick = { menu = false; c.onListMenu("archive") },
                                )
                                DropdownMenuItem(
                                    text = { Text("删除清单", color = cs.error) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = cs.error) },
                                    onClick = { menu = false; c.onListMenu("delete") },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A todo over the page, near full height; smoothly hides on close, save or delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoDetailSheet(todoId: String, onDismiss: () -> Unit, onOpenTodo: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    GlassSheet(onDismissRequest = onDismiss, sheetState = state, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        TodoDetailContent(todoId, onClose = dismiss, onOpenTodo = onOpenTodo, inSheet = true)
    }
}

/** Surface delivery problems when there is a reminder to deliver or a missed one to review. */
@Composable
fun ReminderBanners(vm: TodoViewModel, onGuide: () -> Unit, showGuideHint: Boolean = true) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val missed by vm.missed.collectAsStateWithLifecycle()
    val data by vm.data.collectAsStateWithLifecycle()
    val pending = remember(data) {
        data?.todos?.any { ReminderState.pending(it) != null } == true
    }
    val pendingStrong = remember(data) {
        data?.todos?.any { it.strongRemind && ReminderState.pending(it) != null } == true
    }
    var notificationsOn by remember { mutableStateOf(true) }
    var exactOn by remember { mutableStateOf(true) }
    var fullScreenOn by remember { mutableStateOf(true) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            notificationsOn = container.reminders.notificationsEnabled()
            exactOn = container.reminders.exactAllowed()
            fullScreenOn = container.reminders.fullScreenAllowed()
            container.reminders.refreshMissed()
        }
    }
    val askNotifications = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        notificationsOn = container.reminders.notificationsEnabled()
    }
    fun openSettingSafely(intent: Intent) {
        val ok = runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (!ok) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val off = missed.count { it.notificationsOff }
        if (!notificationsOn && (pending || off > 0)) {
            Banner(
                if (off > 0) "通知已关闭，期间错过 $off 条提醒" else "通知已关闭，提醒无法送达",
                "去开启",
            ) {
                if (Build.VERSION.SDK_INT >= 33 && !com.assetboard.reminder.ReminderScheduler.hasNotificationPermission(context)) {
                    askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openSettingSafely(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
            }
        } else if (pending && !exactOn && Build.VERSION.SDK_INT >= 31) {
            Banner("精确闹钟权限已关闭，提醒最多可能晚 10 分钟", "去开启") {
                openSettingSafely(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri()))
            }
        }
        if (notificationsOn && pendingStrong && Build.VERSION.SDK_INT >= 34 && !fullScreenOn) {
            Banner("全屏强提醒权限未开启，锁屏无法全屏亮起", "去开启") {
                openSettingSafely(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, "package:${context.packageName}".toUri()))
            }
        }
        if (missed.isNotEmpty()) {
            Surface(color = cs.secondaryContainer, shape = MaterialTheme.shapes.large) {
                Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.NotificationsOff, null, tint = cs.onSecondaryContainer, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("错过的提醒（${missed.size}）", style = MaterialTheme.typography.titleSmall, color = cs.onSecondaryContainer, modifier = Modifier.weight(1f))
                        TextButton(onClick = vm::clearMissed) { Text("知道了") }
                    }
                    missed.takeLast(5).reversed().forEach {
                        Text(
                            "${Dates.dateTime(it.at)}  ${it.title}" + if (it.notificationsOff) "（通知已关闭）" else "",
                            style = MaterialTheme.typography.bodySmall, color = cs.onSecondaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                }
            }
        }
        val guideSeen by container.settings.reminderGuideSeen.collectAsStateWithLifecycle()
        if (showGuideHint && !guideSeen && pending && notificationsOn && exactOn && (!pendingStrong || fullScreenOn)) {
            Banner("检查提醒设置，测试这台手机能否准时提醒", "开始", warning = false) { onGuide() }
        }
    }
}

@Composable
private fun Banner(text: String, action: String, warning: Boolean = true, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tint = if (warning) cs.error else cs.primary
    Surface(color = tint.copy(alpha = 0.08f), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(tint))
            Spacer(Modifier.width(10.dp))
            // Balanced lines: a wrap never leaves one character alone on the second line.
            Text(text, style = MaterialTheme.typography.bodySmall.copy(lineBreak = LineBreak.Heading), color = cs.onSurface, modifier = Modifier.weight(1f))
            TextButton(onClick = onClick) { Text(action, color = tint) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var name by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    DelayedFocusEffect(focusRequester = focus)

    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        val pillShape = RoundedCornerShape(50)

        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = title,
                subtitle = "用分区把清单里的待办拆成清晰的推进阶段",
                icon = Icons.Outlined.ViewAgenda,
                accent = cs.primary,
                closeDescription = "关闭",
                onClose = dismiss,
            )

            SheetGroupCard {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("分区名称") },
                    placeholder = { Text("例如：第一阶段 / 实验 / 采购") },
                    singleLine = true,
                    shape = FieldShape,
                    colors = glassFieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (name.isNotBlank()) {
                                runAfterHide { onSave(name.trim()) }
                            }
                        },
                    ),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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

                val saveSource = remember { MutableInteractionSource() }
                Button(
                    onClick = { runAfterHide { onSave(name.trim()) } },
                    enabled = name.isNotBlank(),
                    interactionSource = saveSource,
                    shape = pillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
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
}

private fun Set<String>.toggle(id: String) = if (id in this) this - id else this + id

private fun buildLines(d: TodoData, view: TodoView?, listId: String?, today: LocalDate): List<Line> = when {
    view == TodoView.TODAY -> TodoViews.today(d.todos, today).map { Line.Item(it, band = TodoViews.todayBand(it)) }
    view == TodoView.UPCOMING -> TodoViews.upcoming(d.todos, today).flatMap { (date, rows) ->
        listOf(Line.Header("h-$date", dayTitle(date, today))) +
            rows.map { Line.Item(it, band = if (it.done) null else "$date", planDate = date) }
    }
    view == TodoView.INBOX -> TodoViews.inbox(d.todos, today).map { Line.Item(it, band = if (it.done) null else "inbox") }
    view == TodoView.SOMEDAY -> TodoViews.someday(d.todos, today).map { Line.Item(it, band = if (it.done) null else "someday") }
    view == TodoView.LOGBOOK -> TodoViews.logbook(d.todos).groupBy { TodoViews.localDate(it.completedAt!!) }.flatMap { (date, rows) ->
        listOf(Line.Header("h-$date", dayTitle(date, today))) + rows.map { Line.Item(ViewRow(it, done = true, overdue = false)) }
    }
    listId != null -> {
        val rows = TodoViews.list(listId, d.todos, today)
        val sections = d.sections.filter { it.listId == listId }.sortedBy { it.sortOrder }
        val loose = rows.filter { it.todo.sectionId == null || sections.none { s -> s.id == it.todo.sectionId } }
        // One band over the whole list: a row crosses a section's title into that section.
        fun band(r: ViewRow) = if (r.done) null else LIST_BAND
        loose.map { Line.Item(it, band = band(it)) } + sections.flatMap { s ->
            listOf(Line.Header("s-${s.id}", s.name, s.id)) + rows.filter { it.todo.sectionId == s.id }.map { Line.Item(it, s.id, band(it)) }
        }
    }
    else -> emptyList()
}

@Composable
private fun HeaderLine(line: Line.Header, modifier: Modifier, onRename: (String, String) -> Unit, onDelete: (String) -> Unit, onMove: (String, Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().padding(start = 22.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(line.title, style = MaterialTheme.typography.titleSmall, color = if (line.sectionId != null) cs.primary else cs.onSurfaceVariant)
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .weight(1f)
                .height(0.75.dp)
                .background(Brush.horizontalGradient(listOf(cs.outlineVariant.copy(alpha = 0.72f), Color.Transparent))),
        )
        if (line.sectionId != null) {
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.MoreVert, "分区菜单", Modifier.size(18.dp)) }
                DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(18.dp)) {
                    DropdownMenuItem(
                        text = { Text("重命名") },
                        leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                        onClick = { menu = false; onRename(line.sectionId, line.title) },
                    )
                    DropdownMenuItem(
                        text = { Text("上移") },
                        leadingIcon = { Icon(Icons.Rounded.KeyboardArrowUp, null) },
                        onClick = { menu = false; onMove(line.sectionId, -1) },
                    )
                    DropdownMenuItem(
                        text = { Text("下移") },
                        leadingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, null) },
                        onClick = { menu = false; onMove(line.sectionId, 1) },
                    )
                    DropdownMenuItem(
                        text = { Text("删除分区", color = cs.error) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = cs.error) },
                        onClick = { menu = false; onDelete(line.sectionId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ListNotes(list: TodoList, today: LocalDate) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val tint = if (list.deadline != null) cs.error.copy(alpha = 0.045f) else cs.primary.copy(alpha = 0.035f)
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .glass(shape, glass, tint = tint)
            .clip(shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        list.deadline?.let {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Event, null, tint = cs.error, modifier = Modifier.size(14.dp))
                Text(
                    Deadline.label(LocalDate.parse(it), rememberDeadlineNow()),
                    style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                    color = cs.error,
                )
            }
        }
        if (list.notes.isNotBlank()) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.StickyNote2, null, tint = cs.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp).size(14.dp))
                Text(list.notes, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

private fun LazyListScope.archivedLists(d: TodoData, vm: TodoViewModel) {
    val archived = d.lists.filter { it.archivedAt != null }
    if (archived.isEmpty()) return
    item("archived-header") {
        Text("已归档的清单", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp))
    }
    items(archived, key = { "archived-" + it.id }) { l ->
        ListRow(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer),
            title = l.name,
            subtitle = "归档于 " + Dates.date(l.archivedAt!!),
            leading = { Icon(Icons.Outlined.Archive, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailing = { TextButton(onClick = { vm.setArchived(l.id, false) }) { Text("取消归档") } },
            chevron = false,
        )
    }
}

@Composable
private fun EmptyView(
    view: TodoView?,
    modifier: Modifier = Modifier,
    onCreate: (() -> Unit)? = null,
) {
    val text = when (view) {
        TodoView.TODAY -> "今天没有要做的事"
        TodoView.INBOX -> "收件箱是空的。想到什么先记在这里，之后再安排。"
        TodoView.UPCOMING -> "没有安排在以后的待办"
        TodoView.SOMEDAY -> "没有「以后再说」的事"
        TodoView.LOGBOOK -> "完成的待办会按时间记在这里"
        null -> "这个清单还是空的"
    }
    val style = view?.let { viewStyles.getValue(it) }
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val accent = style?.start ?: cs.primary
    Column(
        modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 42.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = if (dark) 0.14f else 0.08f))
                .border(0.75.dp, accent.copy(alpha = if (dark) 0.26f else 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (dark) 0.22f else 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    style?.icon ?: Icons.Outlined.FormatListBulleted,
                    null,
                    tint = if (dark) accent else (style?.end ?: cs.primary),
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (onCreate != null) {
            Spacer(Modifier.height(16.dp))
            val createSource = remember { MutableInteractionSource() }
            val pillShape = RoundedCornerShape(50)
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(pillShape)
                    .clickable(
                        interactionSource = createSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onCreate,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier
                        .height(38.dp)
                        .pressScale(createSource, 0.95f)
                        .glassControlSurface(pillShape, glass)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                    Text(
                        "新建待办",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListEditDialog(list: TodoList, onDismiss: () -> Unit, onSave: (String, String, LocalDate?) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var name by rememberSaveable { mutableStateOf(list.name) }
    var notes by rememberSaveable { mutableStateOf(list.notes) }
    var deadline by rememberSaveable { mutableStateOf(list.deadline) }
    var picking by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    DelayedFocusEffect(focusRequester = focus)

    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        val pillShape = RoundedCornerShape(50)

        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "编辑清单",
                subtitle = "修改清单名称、备注说明与项目截止日期",
                icon = Icons.Outlined.Edit,
                accent = cs.primary,
                closeDescription = "关闭",
                onClose = dismiss,
            )

            SheetGroupCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("名称") },
                        singleLine = true,
                        shape = FieldShape,
                        colors = glassFieldColors(),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("备注") },
                        minLines = 2,
                        maxLines = 5,
                        shape = FieldShape,
                        colors = glassFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(cs.onSurface.copy(alpha = if (dark) 0.06f else 0.035f))
                            .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                            .clickable { picking = true }
                            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Event,
                            null,
                            tint = if (deadline != null) cs.primary else cs.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            deadline?.let { Deadline.label(LocalDate.parse(it), rememberDeadlineNow()) } ?: "没有截止日",
                            style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                            color = if (deadline != null) cs.onSurface else cs.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { picking = true }) { Text("选择") }
                        if (deadline != null) {
                            TextButton(onClick = { deadline = null }) { Text("清除", color = cs.error) }
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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

                val saveSource = remember { MutableInteractionSource() }
                Button(
                    onClick = { runAfterHide { onSave(name, notes, deadline?.let(LocalDate::parse)) } },
                    enabled = name.isNotBlank(),
                    interactionSource = saveSource,
                    shape = pillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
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
    if (picking) {
        DatePickDialog(
            initial = deadline?.let(LocalDate::parse) ?: AppClock.today(),
            maxDate = null,
            onDismiss = { picking = false },
            onPick = {
                deadline = it.toString()
                picking = false
            },
        )
    }
}
