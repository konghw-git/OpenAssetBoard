package com.assetboard.ui.todo

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import com.assetboard.domain.todo.Deadline
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.AppContainer
import com.assetboard.data.CalendarChoice
import com.assetboard.data.CalendarEvent
import com.assetboard.data.CalendarExporter
import com.assetboard.data.CalendarLink
import com.assetboard.data.ChecklistItem
import com.assetboard.data.TimeChange
import com.assetboard.data.Todo
import com.assetboard.data.TodoKind
import com.assetboard.data.TodoList
import com.assetboard.data.TodoSection
import com.assetboard.data.UndoOutcome
import com.assetboard.domain.Dates
import com.assetboard.domain.calendar.ChineseCalendar
import com.assetboard.domain.todo.IntervalUnit
import com.assetboard.domain.todo.Recurrence
import com.assetboard.domain.todo.ReminderState
import com.assetboard.domain.todo.RepeatRule
import com.assetboard.domain.todo.RepeatType
import com.assetboard.domain.todo.TodoViews
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.AmbientPage
import com.assetboard.ui.components.CalendarPickerDialog
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.DustHost
import com.assetboard.ui.components.DustState
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.ListPickerDialog
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.LocalDust
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.PrimaryActionButton
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.UndoEvent
import com.assetboard.ui.components.UndoMessages
import com.assetboard.ui.components.contrastingInkOn
import com.assetboard.ui.components.dissolvable
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

data class DetailState(
    val todo: Todo?,
    val checklist: List<ChecklistItem>,
    val lists: List<TodoList>,
    val sections: List<TodoSection>,
    val source: Todo?,
    val loaded: Boolean,
)

@OptIn(FlowPreview::class)
class TodoDetailViewModel(container: AppContainer, private val id: String) : ActionViewModel(container) {
    private val repo = container.todos
    val state: StateFlow<DetailState> = repo.data.map { d ->
        val t = d?.todoById?.get(id)
        DetailState(
            todo = t,
            checklist = d?.checklistByTodo?.get(id).orEmpty().sortedBy { it.sortOrder },
            lists = d?.lists?.filter { it.archivedAt == null }.orEmpty(),
            sections = d?.sections.orEmpty(),
            source = t?.repeatSourceId?.let { d?.todoById?.get(it) },
            loaded = d != null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailState(null, emptyList(), emptyList(), emptyList(), null, false))

    val events = MutableSharedFlow<UndoEvent>(extraBufferCapacity = 4)
    val confirmRecord = MutableStateFlow(false)
    private val title = MutableStateFlow<String?>(null)
    val pendingTitle: StateFlow<String?> = title.asStateFlow()
    private val notes = MutableStateFlow<String?>(null)
    val pendingNotes: StateFlow<String?> = notes.asStateFlow()
    private val itemEdits = MutableStateFlow<Map<String, String>>(emptyMap())
    val pendingItems: StateFlow<Map<String, String>> = itemEdits.asStateFlow()
    // Text fields must see their last input synchronously; a collected flow can echo stale text.
    var newItem by mutableStateOf("")
    /** One text write at a time, each writing the latest text, so an older one never lands last. */
    private val textLock = Mutex()

    init {
        launchBound { title.debounce(600).collect { runCatching { commitText() } } }
        launchBound { notes.debounce(600).collect { runCatching { commitText() } } }
        launchBound { itemEdits.debounce(600).collect { runCatching { commitText() } } }
        viewModelScope.launch(Dispatchers.IO) {
            repo.data.filterNotNull().collect { d ->
                runCatching { container.calendar.syncWith(d) }
            }
        }
    }

    fun editTitle(v: String) { title.value = v }
    fun editNotes(v: String) { notes.value = v }

    fun save(onDone: () -> Unit) = action(onSuccess = onDone) { commitText(includeNewItem = true) }

    /** Writes the typed title and notes now; the repository skips what is already saved. */
    private suspend fun commitText(includeNewItem: Boolean = false) = textLock.withLock {
        val snapTitle = title.value
        if (snapTitle != null) {
            if (snapTitle.isNotBlank()) repo.setTitle(id, snapTitle)
            if (title.value == snapTitle) title.value = null
        }
        val snapNotes = notes.value
        if (snapNotes != null) {
            repo.setNotes(id, snapNotes)
            if (notes.value == snapNotes) notes.value = null
        }
        val snapItems = itemEdits.value
        if (snapItems.isNotEmpty()) {
            for ((itemId, text) in snapItems) if (text.isNotBlank()) repo.setChecklistText(itemId, text)
            itemEdits.value = itemEdits.value.filterNot { (k, v) -> snapItems[k] == v }
        }
        if (includeNewItem) {
            val text = newItem
            if (text.isNotBlank()) {
                repo.addChecklistItem(id, text)
                if (newItem == text) newItem = ""
            }
        }
    }

    /** Leaving the page: write pending text now, on the app scope so it outlives the screen. */
    fun flush(container: AppContainer) {
        if (title.value == null && notes.value == null && itemEdits.value.isEmpty() && newItem.isBlank()) return
        container.appScope.launch(epoch) { runCatching { commitText(includeNewItem = true) } }
    }

    fun setPlan(date: LocalDate?, time: LocalTime?) = action { repo.setPlan(id, date, time) }
    fun setSomeday(v: Boolean) = action { repo.setSomeday(id, v) }
    fun setDeadline(d: LocalDate?) = action { repo.setDeadline(id, d) }
    fun setImportant(v: Boolean) = action { repo.setImportant(id, v) }
    fun setStrong(v: Boolean) = action { repo.setStrongRemind(id, v) }
    fun setRemindBefore(minutes: Int) = action { repo.setRemindBefore(id, minutes) }
    fun setRepeat(rule: RepeatRule?, onDone: () -> Unit) = action(onSuccess = onDone) { repo.setRepeat(id, rule) }
    fun move(listId: String?, sectionId: String?) = action { repo.move(id, listId, sectionId) }
    fun addItem() = action { commitText(includeNewItem = true) }
    fun toggleItem(itemId: String) = action { repo.toggleChecklist(itemId) }
    fun editItem(itemId: String, text: String) { itemEdits.value = itemEdits.value + (itemId to text) }
    fun moveChecklist(itemId: String, into: String, before: String?) = action {
        commitText()
        val undo = repo.moveChecklistItem(itemId, into, before) ?: return@action
        events.tryEmit(UndoEvent("已移动检查项") { repo.undoChecklistMove(undo) })
    }
    /** A checklist item dragged out of the todo becomes a todo of its own. */
    fun extractItem(itemId: String) = action {
        commitText()
        itemEdits.value = itemEdits.value - itemId
        val extract = repo.extractChecklistItem(itemId) ?: return@action
        events.tryEmit(UndoEvent("「${extract.item.text.take(14)}」已变成独立待办") { repo.undoExtract(extract) })
    }
    fun deleteItem(itemId: String) = action {
        commitText()
        itemEdits.value = itemEdits.value - itemId
        val item = repo.deleteChecklistItem(itemId) ?: return@action
        events.tryEmit(UndoEvent("已删除检查项「${item.text.take(14)}」") { repo.restoreChecklistItem(item) })
    }

    fun undo(e: UndoEvent) {
        val u = e.undo ?: return
        action { u() }
    }

    // Completing and skipping copy the title into the record and fix the undo revision, and the
    // trash keeps what was deleted, so the typed text goes in first.
    fun complete() = action {
        val t = state.value.todo ?: return@action
        val today = repo.today()
        val wasOverdueRepeat = t.kind == TodoKind.REPEAT_SOURCE &&
            TodoViews.parse(t.planDate)?.isBefore(today) == true
        commitText(includeNewItem = true)
        repo.complete(t.id, t.stateSeq)
        val next = if (wasOverdueRepeat) repo.todo(t.id) else null
        val landedOnToday = next != null && TodoViews.isOpen(next) && next.planDate == today.toString()
        val msg = when {
            landedOnToday -> "已补完逾期期次，现已推进到今天（无需再做可点「跳过本期」）"
            t.kind == TodoKind.REPEAT_SOURCE -> "本期已完成，已排到下一期"
            else -> "已完成"
        }
        events.tryEmit(UndoEvent(msg))
    }

    fun uncomplete(deleteOnly: Boolean = false) = action {
        if (repo.uncomplete(id, deleteOnly) == UndoOutcome.NEEDS_CONFIRM) confirmRecord.value = true
    }

    fun skip() = action {
        val t = state.value.todo ?: return@action
        commitText(includeNewItem = true)
        repo.skip(t.id, t.stateSeq)
        events.tryEmit(UndoEvent("已跳过本期"))
    }

    fun delete(onDeleted: () -> Unit) = action(onSuccess = onDeleted) {
        commitText()
        repo.delete(id)
    }
}

/** The detail as a page of its own: notification taps that land outside the todo tab, tests. */
@Composable
fun TodoDetailScreen(todoId: String, onBack: () -> Unit, onOpenTodo: (String) -> Unit) {
    AmbientPage {
        TodoDetailContent(
            todoId,
            onClose = onBack,
            onOpenTodo = onOpenTodo,
            inSheet = false,
            modifier = Modifier.statusBarsPadding().navigationBarsPadding(),
        )
    }
}

/** A view model store that lives exactly as long as this todo's content is composed. */
@Composable
private fun rememberDetailOwner(todoId: String): ViewModelStoreOwner {
    val owner = remember(todoId) {
        object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
    }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    return owner
}

/** The todo's page: title and notes, checklist, schedule, list. [inSheet] drops the back arrow for a close. */
@Composable
fun TodoDetailContent(todoId: String, onClose: () -> Unit, onOpenTodo: (String) -> Unit, inSheet: Boolean, modifier: Modifier = Modifier) {
    val container = LocalContainer.current
    // A store of its own, dropped when the page or sheet goes: the home screen's store would
    // otherwise keep one ViewModel, and its mapping of every todo change, per todo ever opened.
    val owner = rememberDetailOwner(todoId)
    val vm: TodoDetailViewModel = viewModel(viewModelStoreOwner = owner) { TodoDetailViewModel(container, todoId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val dirtyTitle by vm.pendingTitle.collectAsStateWithLifecycle()
    val dirtyNotes by vm.pendingNotes.collectAsStateWithLifecycle()
    val dirtyItems by vm.pendingItems.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val confirmRecord by vm.confirmRecord.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val today = rememberToday()
    ErrorDialog(error) { vm.error.value = null }
    UndoMessages(vm.events, snackbar, vm::undo)
    // The detail is usually a sheet, a window over the app's dust overlay: it has dust of its own.
    val dust = remember { DustState() }
    DisposableEffect(vm) { onDispose { vm.flush(container) } }
    // Retain the last non-null todo while a smooth sheet dismiss animation runs after deletion.
    var retainedTodo by remember(todoId) { mutableStateOf<Todo?>(null) }
    state.todo?.let { retainedTodo = it }
    LaunchedEffect(state.loaded, state.todo) { if (state.loaded && state.todo == null) onClose() }
    val t = state.todo ?: retainedTodo ?: return
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val askNotifications = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}
    // The first time of day is the moment to ask for the notification permission.
    fun askForNotifications() {
        if (android.os.Build.VERSION.SDK_INT >= 33 && !com.assetboard.reminder.ReminderScheduler.hasNotificationPermission(context)) {
            askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val record = t.kind == TodoKind.COMPLETION
    val done = !TodoViews.isOpen(t)
    val endedRepeat = t.kind == TodoKind.REPEAT_SOURCE && t.repeatEndedAt != null
    val editable = state.todo != null && !record && !endedRepeat
    val leave = { if (editable) vm.save(onClose) else onClose() }
    androidx.activity.compose.BackHandler(enabled = !inSheet) { leave() }
    val detailScroll = rememberScrollState()
    // The phone's calendar: the chosen one, its picker, and where this todo's event lives.
    val calendarScope = rememberCoroutineScope()
    val calendar = container.calendar
    var calendarLink by remember(t.id) { mutableStateOf(calendar.link(t.id)) }
    LaunchedEffect(t) { calendarLink = calendar.link(t.id) }
    var fullScreenAllowed by remember { mutableStateOf(container.reminders.fullScreenAllowed()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            fullScreenAllowed = container.reminders.fullScreenAllowed()
        }
    }
    fun openFullScreenPermission() {
        if (Build.VERSION.SDK_INT >= 34) {
            val pkgUri = "package:${context.packageName}".toUri()
            val ok = runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkgUri)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.isSuccess
            if (!ok) {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
        }
    }
    var calendarChoices by remember { mutableStateOf(emptyList<CalendarChoice>()) }
    var pickingCalendar by remember { mutableStateOf(false) }
    var calendarBusy by remember { mutableStateOf(false) }
    fun calendarDescription(): String = CalendarExporter.buildDescription(
        t = t,
        listName = state.lists.firstOrNull { it.id == t.listId }?.name,
        checklist = state.checklist,
    )
    fun writeCalendar(choice: CalendarChoice) {
        val date = TodoViews.parse(t.planDate)
        if (date == null) {
            vm.events.tryEmit(UndoEvent("先给这条待办选一个计划日"))
            return
        }
        calendarBusy = true
        calendarScope.launch {
            val written = withContext(Dispatchers.IO) {
                calendar.write(
                    t.id, choice.id,
                    CalendarEvent(t.title, calendarDescription(), date, t.remindTime?.let(LocalTime::parse)),
                )
            }
            calendarBusy = false
            if (written != null) {
                calendarLink = calendar.link(t.id)
                vm.events.tryEmit(UndoEvent("已写入日历「${choice.name}」"))
            } else {
                vm.events.tryEmit(UndoEvent("没能写入日历，检查权限或换一个日历"))
            }
        }
    }
    fun exportCalendar() {
        val choice = calendar.chosen()
        if (choice == null) {
            calendarChoices = calendar.calendars()
            pickingCalendar = true
        } else {
            writeCalendar(choice)
        }
    }
    val askCalendar = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { grant ->
        if (grant.values.all { it }) exportCalendar()
        else vm.events.tryEmit(UndoEvent("没有日历权限，无法写入"))
    }
    fun exportToCalendar() {
        if (!calendar.hasPermission()) askCalendar.launch(CalendarExporter.required) else exportCalendar()
    }
    fun removeFromCalendar() {
        calendarScope.launch {
            val removed = withContext(Dispatchers.IO) { calendar.remove(t.id) }
            calendarLink = null
            vm.events.tryEmit(UndoEvent(if (removed) "已从日历移除" else "日历里已经没有这条了"))
        }
    }
    val checklistDrag = rememberChecklistDragState(
        state.checklist, if (!done) setOf(t.id) else emptySet(),
        scroll = { detailScroll.scrollBy(it) }, onMove = vm::moveChecklist,
        onExtract = { itemId, _ -> vm.extractItem(itemId) },
    )

    val listIndex = state.lists.indexOfFirst { it.id == t.listId }
    val listColor = if (listIndex >= 0) AppTheme.extra.group(listIndex) else null
    val listName = if (listIndex >= 0) state.lists[listIndex].name else null
    val heroAccent = when {
        t.important && !done -> cs.error
        listColor != null -> listColor
        else -> cs.primary
    }
    val checklistProgress = if (state.checklist.isNotEmpty()) {
        state.checklist.count { it.done }.toFloat() / state.checklist.size
    } else {
        null
    }

    Box(modifier.fillMaxWidth().checklistDragHost(checklistDrag)) {
        CompositionLocalProvider(LocalDust provides dust, LocalChecklistDrag provides checklistDrag) {
            Column(Modifier.fillMaxWidth()) {
                TodoDetailArtHeader(
                    record = record,
                    important = t.important && !done,
                    repeat = t.kind == TodoKind.REPEAT_SOURCE,
                    done = done,
                    accent = heroAccent,
                    inSheet = inSheet,
                    editable = editable,
                    onLeave = leave,
                    onSaveReturn = { vm.save(onClose) },
                    menuOpen = menu,
                    onMenuToggle = { menu = it },
                    canSkip = state.todo != null && t.kind == TodoKind.REPEAT_SOURCE && !endedRepeat,
                    onSkip = { menu = false; vm.skip() },
                    onDelete = { menu = false; vm.delete(onClose) },
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .checklistViewport(checklistDrag)
                        .verticalScrollWithIndicator(detailScroll)
                        .imePadding()
                        .then(if (inSheet) Modifier.navigationBarsPadding() else Modifier)
                        .padding(horizontal = 16.dp)
                        .padding(top = 4.dp, bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Hero Title & Notes Card
                    SectionCard(contentPadding = PaddingValues(0.dp)) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .drawBehind {
                                    // Soft top ambient watercolor glow tinted by the todo's semantic accent
                                    drawRect(
                                        Brush.verticalGradient(
                                            listOf(
                                                heroAccent.copy(alpha = if (dark) 0.14f else 0.08f),
                                                Color.Transparent,
                                            ),
                                            startY = 0f,
                                            endY = 76.dp.toPx(),
                                        ),
                                    )
                                    // Delicate 2.5dp top editorial accent ribbon
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            listOf(
                                                heroAccent.copy(alpha = 0.85f),
                                                heroAccent.copy(alpha = 0.40f),
                                                Color.Transparent,
                                            ),
                                        ),
                                        topLeft = Offset.Zero,
                                        size = Size(size.width, 2.5.dp.toPx()),
                                    )
                                    // Subtle botanical sparkle doodle in upper-right corner
                                    val dx = size.width - 22.dp.toPx()
                                    val dy = 20.dp.toPx()
                                    val sr = 4.5.dp.toPx()
                                    val star = Path().apply {
                                        moveTo(dx, dy - sr)
                                        quadraticTo(dx, dy, dx + sr, dy)
                                        quadraticTo(dx, dy, dx, dy + sr)
                                        quadraticTo(dx, dy, dx - sr, dy)
                                        quadraticTo(dx, dy, dx, dy - sr)
                                        close()
                                    }
                                    drawPath(star, heroAccent.copy(alpha = if (dark) 0.22f else 0.14f))
                                    val dotR = 1.6.dp.toPx()
                                    drawCircle(
                                        heroAccent.copy(alpha = if (dark) 0.16f else 0.11f),
                                        radius = dotR,
                                        center = Offset(dx - 9.dp.toPx(), dy + 6.dp.toPx()),
                                    )
                                },
                        ) {
                            Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)) {
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    CheckCircle(
                                        checked = done,
                                        important = t.important,
                                        label = t.title,
                                        repeat = t.kind == TodoKind.REPEAT_SOURCE,
                                        hasReminder = !done && t.remindTime != null,
                                        strongRemind = t.strongRemind,
                                        checklistProgress = checklistProgress,
                                        enabled = state.todo != null && (record || (t.kind == TodoKind.ORDINARY && done) || !endedRepeat),
                                        onToggle = {
                                            if (record || (t.kind == TodoKind.ORDINARY && done)) vm.uncomplete()
                                            else if (!endedRepeat) vm.complete()
                                        },
                                    )
                                    var title by rememberSaveable(t.id) { mutableStateOf(t.title) }
                                    var titleFocused by remember(t.id) { mutableStateOf(false) }
                                    LaunchedEffect(t.title, dirtyTitle, titleFocused) {
                                        if (!titleFocused && dirtyTitle == null && title != t.title) {
                                            title = t.title
                                        }
                                    }
                                    Box(Modifier.weight(1f).padding(top = 8.dp, bottom = 8.dp)) {
                                        if (title.isEmpty() && editable) {
                                            Text(
                                                "待办标题",
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontSize = 21.sp,
                                                    lineHeight = 28.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    letterSpacing = (-0.3).sp,
                                                ),
                                                color = cs.outline,
                                            )
                                        }
                                        BasicTextField(
                                            value = title,
                                            onValueChange = { title = it.replace("\n", ""); vm.editTitle(title) },
                                            readOnly = !editable,
                                            textStyle = MaterialTheme.typography.titleLarge.copy(
                                                fontSize = 21.sp,
                                                lineHeight = 28.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = (-0.3).sp,
                                                color = if (done) cs.onSurfaceVariant else cs.onSurface,
                                                textDecoration = if (done) TextDecoration.LineThrough else null,
                                            ),
                                            cursorBrush = SolidColor(cs.primary),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onFocusChanged { titleFocused = it.isFocused },
                                        )
                                    }
                                }
                                RowDivider(startIndent = 52.dp)
                                var notes by rememberSaveable(t.id) { mutableStateOf(t.notes) }
                                var notesFocused by remember(t.id) { mutableStateOf(false) }
                                LaunchedEffect(t.notes, dirtyNotes, notesFocused) {
                                    if (!notesFocused && dirtyNotes == null && notes != t.notes) {
                                        notes = t.notes
                                    }
                                }
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 10.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Box(
                                        Modifier.width(TodoCheckWidth).padding(top = 3.dp),
                                        contentAlignment = Alignment.TopCenter,
                                    ) {
                                        Icon(
                                            Icons.Outlined.StickyNote2,
                                            contentDescription = null,
                                            tint = if (notes.isNotBlank()) heroAccent.copy(alpha = 0.72f) else cs.outline.copy(alpha = 0.55f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Box(Modifier.weight(1f).heightIn(min = 38.dp)) {
                                        if (notes.isEmpty() && editable) {
                                            Text(
                                                "备注",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 22.sp),
                                                color = cs.outline.copy(alpha = 0.85f),
                                            )
                                        }
                                        BasicTextField(
                                            value = notes,
                                            onValueChange = { notes = it; vm.editNotes(it) },
                                            readOnly = !editable,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 14.5.sp,
                                                lineHeight = 22.sp,
                                                color = cs.onSurface,
                                            ),
                                            cursorBrush = SolidColor(cs.primary),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onFocusChanged { notesFocused = it.isFocused },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.checklist.isNotEmpty() || editable) Checklist(t.id, state.checklist, dirtyItems, today, editable, vm)

                    if (record) {
                        RecordCard(t, state.source, onOpenSource = { state.source?.let { onOpenTodo(it.id) } }, onUndo = { vm.uncomplete() })
                    } else {
                        Schedule(
                            t, today, editable, onDialog = { dialog = it }, vm = vm,
                            fullScreenAllowed = fullScreenAllowed,
                            onOpenFullScreenPermission = ::openFullScreenPermission,
                            calendarLink = calendarLink, calendarName = calendar.chosenName(), calendarBusy = calendarBusy,
                            onCalendar = ::exportToCalendar, onRemoveCalendar = ::removeFromCalendar,
                        )
                        SectionCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                            val folderAccent = listColor ?: cs.primary
                            ListRow(
                                title = "清单",
                                leading = { DetailIconBadge(Icons.Outlined.FormatListBulleted, folderAccent) },
                                trailing = {
                                    if (listName != null) {
                                        ListTagPill(listName, listColor, maxWidth = 148.dp)
                                    } else {
                                        DetailValuePill("收件箱", active = false)
                                    }
                                },
                                onClick = if (editable) ({ dialog = "list" }) else null,
                            )
                            val sections = state.sections.filter { it.listId == t.listId }
                            if (sections.isNotEmpty()) {
                                val secColor = if (dark) Color(0xFFB5A4E3) else Color(0xFF7460A8)
                                val secName = sections.firstOrNull { it.id == t.sectionId }?.name
                                RowDivider(60.dp)
                                ListRow(
                                    title = "分区",
                                    leading = { DetailIconBadge(Icons.Outlined.ViewAgenda, secColor) },
                                    trailing = { DetailValuePill(secName ?: "无分区", active = secName != null, color = secColor) },
                                    onClick = if (editable) ({ dialog = "section" }) else null,
                                )
                            }
                            RowDivider(60.dp)
                            ListRow(
                                title = "重要",
                                modifier = Modifier.toggleable(
                                    value = t.important,
                                    enabled = editable,
                                    role = Role.Switch,
                                    onValueChange = { vm.setImportant(it) },
                                ),
                                leading = { DetailIconBadge(Icons.Default.Flag, cs.error) },
                                trailing = { Switch(t.important, null, enabled = editable) },
                                chevron = false,
                            )
                        }
                        if (!endedRepeat) {
                            Row(
                                Modifier.fillMaxWidth().padding(top = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (done) {
                                    OutlinedButton(
                                        onClick = { vm.uncomplete() },
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.weight(1f).height(48.dp),
                                    ) {
                                        Icon(Icons.AutoMirrored.Outlined.Undo, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("取消完成")
                                    }
                                } else {
                                    PrimaryActionButton(
                                        icon = Icons.Rounded.Check,
                                        text = if (t.kind == TodoKind.REPEAT_SOURCE) "标记本期完成" else "标记待办完成",
                                        onClick = vm::complete,
                                        modifier = Modifier.weight(1f).height(48.dp),
                                    )
                                    if (t.kind == TodoKind.REPEAT_SOURCE) {
                                        OutlinedButton(
                                            onClick = vm::skip,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.height(48.dp),
                                        ) { Text("跳过本期") }
                                    }
                                }
                            }
                        } else {
                            Text(
                                "这条重复待办已经结束，只作为完成记录的来源保留。",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                        val timeParts = buildList {
                            add("创建于 " + Dates.dateTime(t.createdAt))
                            if (t.updatedAt != null && t.updatedAt > t.createdAt) {
                                add("编辑于 " + Dates.dateTime(t.updatedAt))
                            }
                            if (t.completedAt != null) {
                                add("完成于 " + Dates.dateTime(t.completedAt))
                            }
                        }
                        Text(
                            timeParts.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                            color = cs.outline,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        )
                    }
                }
            }
        }
        DustHost(dust)
        GlassSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        ChecklistDragPreview(checklistDrag)
    }

    when (dialog) {
        "plan" -> RescheduleDialog(
            today,
            allowSomeday = t.kind == TodoKind.ORDINARY,
            allowClear = t.kind == TodoKind.ORDINARY,
            onPick = { d, someday, time ->
                dialog = null
                val at = when (time) {
                    TimeChange.Keep -> t.remindTime?.let(LocalTime::parse)
                    TimeChange.Clear -> null
                    is TimeChange.At -> time.time
                }
                if (someday) vm.setSomeday(true) else vm.setPlan(d, at)
                if (at != null) askForNotifications()
            },
            onDismiss = { dialog = null },
            current = TodoViews.parse(t.planDate),
            currentTime = t.remindTime?.let(LocalTime::parse),
        )
        "remind" -> TimePickDialog(
            initial = t.remindTime?.let(LocalTime::parse),
            title = "几点",
            clearLabel = "不定时",
            onDismiss = { dialog = null },
            onPick = { time ->
                dialog = null
                vm.setPlan(TodoViews.parse(t.planDate) ?: today, time)
                askForNotifications()
            },
            onClear = if (t.remindTime != null) ({ dialog = null; vm.setPlan(TodoViews.parse(t.planDate), null) }) else null,
        )
        "advance" -> AdvanceDialog(t.remindBefore, onDismiss = { dialog = null }) { dialog = null; vm.setRemindBefore(it) }
        "deadline" -> DatePickDialog(
            initial = TodoViews.parse(t.deadline) ?: today, maxDate = null,
            onDismiss = { dialog = null }, onPick = { dialog = null; vm.setDeadline(it) },
        )
        "repeat" -> RepeatDialog(
            current = RepeatRule.decodeOrNull(t.repeatRule),
            plan = TodoViews.parse(t.planDate)!!,
            occurrenceCount = t.occurrenceCount,
            onDismiss = { dialog = null },
            onSave = { vm.setRepeat(it) { dialog = null } },
        )
        "list" -> ListPickerDialog(
            title = "移动到", items = listOf<TodoList?>(null) + state.lists, label = { it?.name ?: "收件箱" },
            onPick = { dialog = null; vm.move(it?.id, null) }, onDismiss = { dialog = null },
        )
        "section" -> ListPickerDialog(
            title = "分区", items = listOf<TodoSection?>(null) + state.sections.filter { it.listId == t.listId }, label = { it?.name ?: "无分区" },
            onPick = { dialog = null; vm.move(t.listId, it?.id) }, onDismiss = { dialog = null },
        )
    }
    if (pickingCalendar) {
        CalendarPickerDialog(
            calendarChoices,
            selected = calendar.chosen()?.id,
            onPick = { choice ->
                pickingCalendar = false
                calendar.choose(choice)
                writeCalendar(choice)
            },
            onDismiss = { pickingCalendar = false },
        )
    }
    if (confirmRecord) {
        ConfirmDialog(
            title = "无法还原重复待办",
            text = "撤销只会删除这条完成记录，不会让它变回未完成。",
            confirmLabel = "删除记录",
            destructive = true,
            onConfirm = { vm.confirmRecord.value = false; vm.uncomplete(deleteOnly = true) },
            onDismiss = { vm.confirmRecord.value = false },
        )
    }
}

/**
 * Editorial art top bar for the Todo Detail page: glass navigation action, custom hand-drawn
 * quill-sparkle doodle emblem + ink-washed serif wordmark, sleek emerald "保存并返回" capsule CTA,
 * and glass overflow menu.
 */
@Composable
private fun TodoDetailArtHeader(
    record: Boolean,
    important: Boolean,
    repeat: Boolean,
    done: Boolean,
    accent: Color,
    inSheet: Boolean,
    editable: Boolean,
    onLeave: () -> Unit,
    onSaveReturn: () -> Unit,
    menuOpen: Boolean,
    onMenuToggle: (Boolean) -> Unit,
    canSkip: Boolean,
    onSkip: () -> Unit,
    onDelete: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val titleBrush = remember(dark) {
        if (dark) {
            Brush.verticalGradient(listOf(Color(0xFFF4FAF7), Color(0xFF9EE0CB)))
        } else {
            Brush.verticalGradient(listOf(Color(0xFF0E2B24), Color(0xFF1B5E4E), Color(0xFF2D7A66)))
        }
    }
    val sparkColor = if (dark) AppTheme.extra.gilded.spark else cs.secondary
    val inkColor = cs.primary
    val fontScale = LocalDensity.current.fontScale
    val compactTitle = fontScale >= 1.2f

    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 6.dp),
        content = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeaderAction(
                    icon = if (inSheet) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                    description = if (inSheet) "关闭" else "返回",
                    onClick = onLeave,
                )
                Spacer(Modifier.width(2.dp))
                DetailDoodleEmblem(
                    important = important,
                    repeat = repeat,
                    done = done,
                    record = record,
                    accent = accent,
                    dark = dark,
                )
                Spacer(Modifier.width(7.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = if (record) "完成记录" else "待办详情",
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontSize = if (compactTitle) 17.sp else 19.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = if (compactTitle) 0.5.sp else 1.0.sp,
                            brush = titleBrush,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .semantics { heading() }
                            .drawBehind {
                                val w = size.width
                                val h = size.height
                                val strokeH = 4.dp.toPx()
                                val baseY = h - 1.dp.toPx()
                                val brushPath = Path().apply {
                                    moveTo(-1.dp.toPx(), baseY)
                                    quadraticTo(w * 0.45f, baseY - strokeH * 0.55f, w + 3.dp.toPx(), baseY - strokeH * 0.8f)
                                    quadraticTo(w * 0.48f, baseY + strokeH * 0.35f, -1.dp.toPx(), baseY + strokeH * 0.25f)
                                    close()
                                }
                                drawPath(
                                    path = brushPath,
                                    brush = Brush.horizontalGradient(
                                        0f to inkColor.copy(alpha = if (dark) 0.24f else 0.19f),
                                        0.65f to inkColor.copy(alpha = if (dark) 0.12f else 0.09f),
                                        1f to Color.Transparent,
                                        startX = 0f,
                                        endX = w + 3.dp.toPx(),
                                    ),
                                )
                            },
                    )
                    Canvas(Modifier.padding(start = 1.5.dp, top = 2.dp).size(5.dp)) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val r = 1.9.dp.toPx()
                        val star = Path().apply {
                            moveTo(cx, cy - r)
                            quadraticTo(cx, cy, cx + r, cy)
                            quadraticTo(cx, cy, cx, cy + r)
                            quadraticTo(cx, cy, cx - r, cy)
                            quadraticTo(cx, cy, cx, cy - r)
                            close()
                        }
                        drawPath(star, sparkColor)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (editable) {
                    SaveReturnPill(onClick = onSaveReturn)
                }
                Box {
                    HeaderAction(Icons.Default.MoreVert, "更多", onClick = { onMenuToggle(true) })
                    DropdownMenu(menuOpen, { onMenuToggle(false) }, shape = RoundedCornerShape(18.dp)) {
                        if (canSkip) {
                            DropdownMenuItem(
                                text = { Text("跳过本期") },
                                leadingIcon = { Icon(Icons.Outlined.SkipNext, null) },
                                onClick = onSkip,
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("删除", color = cs.error) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = cs.error) },
                            onClick = onDelete,
                        )
                    }
                }
            }
        },
    ) { children, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val actionsBox = children[1].measure(loose)
        val width = constraints.maxWidth
        val gutter = 6.dp.roundToPx()
        val leftLoose = loose.copy(maxWidth = width)
        val leftBox = children[0].measure(leftLoose)
        val stackActions = leftBox.width + gutter + actionsBox.width > width
        val topHeight = if (stackActions) leftBox.height else maxOf(leftBox.height, actionsBox.height)
        val stackGap = if (stackActions) 2.dp.roundToPx() else 0
        val height = topHeight + if (stackActions) stackGap + actionsBox.height else 0
        layout(width, height) {
            leftBox.placeRelative(0, (topHeight - leftBox.height) / 2)
            actionsBox.placeRelative(
                (width - actionsBox.width).coerceAtLeast(0),
                if (stackActions) topHeight + stackGap else (topHeight - actionsBox.height) / 2,
            )
        }
    }
}

/**
 * Hand-drawn 30dp editorial doodle emblem for the Todo Detail header: watercolor wash halo,
 * sketched mini note page with an ascending checkmark flourish and warm gold 4-point sparkle.
 */
@Composable
private fun DetailDoodleEmblem(
    important: Boolean,
    repeat: Boolean,
    done: Boolean,
    record: Boolean,
    accent: Color,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    val washColors = remember(accent, dark) {
        listOf(
            accent.copy(alpha = if (dark) 0.28f else 0.16f),
            accent.copy(alpha = if (dark) 0.12f else 0.06f),
        )
    }
    val gold = Color(0xFFE7C273)
    Box(
        modifier
            .size(30.dp)
            .clip(shape)
            .background(Brush.linearGradient(washColors))
            .border(0.75.dp, accent.copy(alpha = if (dark) 0.42f else 0.24f), shape),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val washR = (w * 0.44f).coerceAtLeast(1f)
            // Soft warm gold watercolor wash tucked in upper-right
            drawCircle(
                Brush.radialGradient(
                    listOf(gold.copy(alpha = if (dark) 0.26f else 0.30f), Color.Transparent),
                    center = Offset(w * 0.78f, h * 0.24f),
                    radius = washR,
                ),
                radius = washR,
                center = Offset(w * 0.78f, h * 0.24f),
            )
            // Sketched mini card frame
            val pad = w * 0.22f
            drawRoundRect(
                color = accent,
                topLeft = Offset(pad, pad + h * 0.04f),
                size = Size(w - pad * 2f, h - pad * 2f),
                cornerRadius = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx()),
                style = Stroke(width = 1.45.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            // Hand-drawn checkmark or quill flourish inside
            val stroke = Stroke(width = 1.65.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            if (done || record) {
                val check = Path().apply {
                    moveTo(w * 0.35f, h * 0.54f)
                    lineTo(w * 0.47f, h * 0.65f)
                    lineTo(w * 0.68f, h * 0.40f)
                }
                drawPath(check, accent, style = stroke)
            } else if (important) {
                // Crisp exclamation spark
                drawLine(accent, Offset(w * 0.50f, h * 0.38f), Offset(w * 0.50f, h * 0.57f), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(accent, radius = 1.15.dp.toPx(), center = Offset(w * 0.50f, h * 0.68f))
            } else if (repeat) {
                // Miniature curved cycle arc
                drawArc(
                    color = accent,
                    startAngle = -140f,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = Offset(w * 0.34f, h * 0.38f),
                    size = Size(w * 0.32f, h * 0.32f),
                    style = Stroke(width = 1.55.dp.toPx(), cap = StrokeCap.Round),
                )
            } else {
                // Two editorial sketch lines + ascending pen stroke
                drawLine(accent.copy(alpha = 0.85f), Offset(w * 0.34f, h * 0.48f), Offset(w * 0.60f, h * 0.48f), strokeWidth = 1.35.dp.toPx(), cap = StrokeCap.Round)
                drawLine(accent.copy(alpha = 0.58f), Offset(w * 0.34f, h * 0.62f), Offset(w * 0.52f, h * 0.62f), strokeWidth = 1.35.dp.toPx(), cap = StrokeCap.Round)
                drawLine(accent, Offset(w * 0.57f, h * 0.64f), Offset(w * 0.72f, h * 0.40f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
            }
            // Tiny 4-point gold sparkle at top-right
            val sx = w * 0.80f
            val sy = h * 0.20f
            val sr = 2.4.dp.toPx()
            val star = Path().apply {
                moveTo(sx, sy - sr)
                quadraticTo(sx, sy, sx + sr, sy)
                quadraticTo(sx, sy, sx, sy + sr)
                quadraticTo(sx, sy, sx - sr, sy)
                quadraticTo(sx, sy, sx, sy - sr)
                close()
            }
            drawPath(star, gold)
        }
    }
}

/** Sleek emerald capsule CTA button in the Todo Detail top bar. */
@Composable
private fun SaveReturnPill(onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val fill = remember(dark) {
        if (dark) {
            Brush.linearGradient(listOf(Color(0xFF8BD7C0), Color(0xFF63C4A7)))
        } else {
            Brush.linearGradient(listOf(Color(0xFF1B5E4E), Color(0xFF287964)))
        }
    }
    val fg = if (dark) Color(0xFF00362C) else Color(0xFFF5FAF6)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .height(34.dp)
                .pressScale(source, 0.95f)
                .clip(RoundedCornerShape(50))
                .background(fill)
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "保存并返回",
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** Soft-tinted 32dp rounded squircle icon badge for detail rows. */
@Composable
private fun DetailIconBadge(icon: ImageVector, color: Color) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .size(32.dp)
            .clip(shape)
            .background(color.copy(alpha = if (dark) 0.20f else 0.12f))
            .border(0.6.dp, color.copy(alpha = if (dark) 0.28f else 0.18f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
    }
}

/** Crisp right-side value capsule for set schedule/organization fields. */
@Composable
private fun DetailValuePill(
    text: String,
    active: Boolean,
    color: Color = MaterialTheme.colorScheme.primary,
    tabular: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val style = if (tabular) MaterialTheme.typography.labelMedium.merge(NumberStyle) else MaterialTheme.typography.labelMedium
    if (!active) {
        Text(
            text = text,
            style = style,
            color = cs.onSurfaceVariant.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = if (dark) 0.20f else 0.11f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = style,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Schedule(
    t: Todo,
    today: LocalDate,
    editable: Boolean,
    onDialog: (String) -> Unit,
    vm: TodoDetailViewModel,
    fullScreenAllowed: Boolean,
    onOpenFullScreenPermission: () -> Unit,
    calendarLink: CalendarLink?,
    calendarName: String?,
    calendarBusy: Boolean,
    onCalendar: () -> Unit,
    onRemoveCalendar: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val plan = TodoViews.parse(t.planDate)
    val deadline = TodoViews.parse(t.deadline)
    val blue = if (dark) Color(0xFF7CB6F5) else Color(0xFF2D6CB4)
    val amber = if (dark) Color(0xFFF2C16B) else Color(0xFFC27B1A)
    val terracotta = if (dark) Color(0xFFF0927D) else Color(0xFFC6563D)
    val indigo = if (dark) Color(0xFFB39EE8) else Color(0xFF6A52B3)
    val slate = if (dark) Color(0xFF9FB0BC) else Color(0xFF5A6D7A)
    val teal = if (dark) Color(0xFF68D1C4) else Color(0xFF1F8278)

    SectionCard(contentPadding = PaddingValues(top = 10.dp, bottom = 4.dp)) {
        Text(
            "安排",
            style = MaterialTheme.typography.titleSmall,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
        )
        ListRow(
            title = "计划日",
            leading = { DetailIconBadge(Icons.Outlined.CalendarMonth, cs.primary) },
            trailing = {
                val label = when {
                    t.someday -> "以后再说"
                    plan != null -> dayTitle(plan, today)
                    else -> "未安排"
                }
                DetailValuePill(
                    text = label,
                    active = plan != null || t.someday,
                    color = if (t.someday) slate else cs.primary,
                    tabular = plan != null,
                )
            },
            onClick = if (editable) ({ onDialog("plan") }) else null,
        )
        RowDivider(60.dp)
        ListRow(
            title = "时间",
            subtitle = when {
                t.someday -> "「以后再说」的待办不定时"
                t.remindTime != null && t.remindBefore > 0 -> ReminderState.advanceLabel(t.remindBefore) + "提醒"
                else -> "到点提醒"
            },
            leading = { DetailIconBadge(Icons.Outlined.Schedule, blue) },
            trailing = { DetailValuePill(t.remindTime ?: "不定时", active = t.remindTime != null, color = blue, tabular = true) },
            onClick = if (editable && !t.someday) ({ onDialog("remind") }) else null,
        )
        AnimatedVisibility(
            visible = t.remindTime != null,
            enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
            exit = shrinkVertically(Motion.soft()) + fadeOut(tween(Motion.SHORT)),
        ) {
            Column(Modifier.fillMaxWidth()) {
                RowDivider(60.dp)
                ListRow(
                    title = "提前提醒",
                    leading = { DetailIconBadge(Icons.Outlined.NotificationsActive, amber) },
                    trailing = { DetailValuePill(ReminderState.advanceLabel(t.remindBefore), active = t.remindBefore > 0, color = amber, tabular = true) },
                    onClick = if (editable) ({ onDialog("advance") }) else null,
                )
                RowDivider(60.dp)
                ListRow(
                    title = "强提醒",
                    subtitle = "到点全屏响铃，锁屏也会亮，最长 5 分钟",
                    modifier = Modifier.toggleable(
                        value = t.strongRemind,
                        enabled = editable,
                        role = Role.Switch,
                        onValueChange = { on ->
                            vm.setStrong(on)
                            if (on && Build.VERSION.SDK_INT >= 34 && !fullScreenAllowed) {
                                vm.events.tryEmit(UndoEvent("建议开启全屏通知权限，确保锁屏时能亮起"))
                            }
                        },
                    ),
                    leading = { DetailIconBadge(Icons.Outlined.Alarm, cs.error) },
                    trailing = { Switch(t.strongRemind, null, enabled = editable) },
                    chevron = false,
                )
                if (t.strongRemind && Build.VERSION.SDK_INT >= 34 && !fullScreenAllowed) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 60.dp, end = 16.dp, bottom = 8.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(cs.error.copy(alpha = 0.08f))
                            .clickable(role = Role.Button, onClick = onOpenFullScreenPermission)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "全屏通知权限未开启，锁屏时可能无法自动全屏亮起",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "去开启",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.error,
                        )
                    }
                }
            }
        }
        RowDivider(60.dp)
        val deadlineUrgent = deadline != null && (deadline.isBefore(today) || (plan != null && deadline.isBefore(plan)))
        val deadlineNear = deadline != null && !deadlineUrgent && !deadline.isAfter(today.plusDays(2))
        val deadlineTint = when {
            deadlineUrgent -> cs.error
            deadlineNear -> amber
            else -> terracotta
        }
        ListRow(
            title = "截止日",
            subtitleMaxLines = 4,
            subtitle = deadline?.let { Deadline.label(it, rememberDeadlineNow()) }?.let { label ->
                if (plan != null && deadline.isBefore(plan)) "$label\n截止日早于计划日" else label
            },
            leading = { DetailIconBadge(Icons.Outlined.Event, deadlineTint) },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (deadline == null) {
                        DetailValuePill("无", active = false)
                    } else {
                        DetailValuePill(
                            text = "${deadline.monthValue}月${deadline.dayOfMonth}日",
                            active = true,
                            color = deadlineTint,
                            tabular = true,
                        )
                        if (editable) {
                            IconButton(onClick = { vm.setDeadline(null) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.Close, "清除截止日", Modifier.size(16.dp), tint = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            onClick = if (editable) ({ onDialog("deadline") }) else null,
        )
        RowDivider(60.dp)
        val rule = RepeatRule.decodeOrNull(t.repeatRule)
        val progress = rule?.count?.let { n -> "第 ${(t.occurrenceCount - rule.countBase + 1).coerceAtMost(n)} / $n 次" }
        ListRow(
            title = "重复",
            subtitleMaxLines = 4,
            subtitle = listOfNotNull(rule?.untilDate?.let { Deadline.label(LocalDate.parse(it), rememberDeadlineNow()) }, when {
                t.kind == TodoKind.REPEAT_SOURCE && t.repeatEndedAt != null -> "已结束"
                plan == null && t.kind == TodoKind.ORDINARY -> "先设置计划日，才能重复"
                else -> progress
            }).joinToString("\n").ifEmpty { null },
            leading = { DetailIconBadge(Icons.Outlined.Repeat, indigo) },
            trailing = {
                DetailValuePill(
                    text = rule?.let { Recurrence.describe(it.copy(untilDate = null)) } ?: "不重复",
                    active = rule != null,
                    color = indigo,
                )
            },
            onClick = if (editable && plan != null && t.completedAt == null) ({ onDialog("repeat") }) else null,
        )
        if (t.kind == TodoKind.ORDINARY && t.completedAt == null) {
            RowDivider(60.dp)
            ListRow(
                title = "以后再说",
                modifier = Modifier.toggleable(
                    value = t.someday,
                    enabled = editable,
                    role = Role.Switch,
                    onValueChange = { vm.setSomeday(it) },
                ),
                leading = { DetailIconBadge(Icons.Outlined.Archive, slate) },
                trailing = { Switch(t.someday, null, enabled = editable) },
                chevron = false,
            )
        }
        AnimatedVisibility(
            visible = plan != null && !t.someday,
            enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
            exit = shrinkVertically(Motion.soft()) + fadeOut(tween(Motion.SHORT)),
        ) {
            Column(Modifier.fillMaxWidth()) {
                RowDivider(60.dp)
                ListRow(
                    title = if (calendarLink == null) "写入系统日历" else "系统日历",
                    subtitle = when {
                        calendarBusy -> "正在写入…"
                        calendarLink != null -> "已写入" + (calendarName?.let { "「$it」" } ?: "手机日历") + "，修改或完成后会自动同步"
                        else -> "加到手机的每日计划：有时间就是日程，没时间就是全天"
                    },
                    leading = { DetailIconBadge(Icons.Outlined.EventAvailable, teal) },
                    trailing = {
                        if (calendarLink != null) {
                            TextButton(onClick = onRemoveCalendar, enabled = editable) { Text("移除", color = cs.error) }
                        } else {
                            DetailValuePill(if (calendarBusy) "写入中" else "写入", active = true, color = teal)
                        }
                    },
                    onClick = if (editable && !calendarBusy) onCalendar else null,
                )
            }
        }
    }
}

/** How far ahead of its time the reminder goes off: clean Liquid Glass bottom sheet of presets. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdvanceDialog(current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val amber = if (dark) Color(0xFFF2C16B) else Color(0xFFC27B1A)

    GlassSheet(onDismissRequest = onDismiss, accent = amber) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        val pillShape = RoundedCornerShape(50)

        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "提前提醒",
                subtitle = "在设定时刻之前提前发出提醒通知",
                icon = Icons.Outlined.NotificationsActive,
                accent = amber,
                closeDescription = "关闭",
                onClose = dismiss,
            )

            SheetGroupCard {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ReminderState.ADVANCE_CHOICES.forEach { m ->
                        SelectionPill(
                            label = ReminderState.advanceLabel(m),
                            selected = m == current,
                            tint = if (m == current && m > 0) amber else null,
                            onClick = { runAfterHide { onPick(m) } },
                            tabular = true,
                        )
                    }
                }
            }

            val cancelSource = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pressScale(cancelSource, 0.97f)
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
        }
    }
}

@Composable
private fun Checklist(
    todoId: String,
    items: List<ChecklistItem>,
    dirtyItems: Map<String, String>,
    today: LocalDate,
    editable: Boolean,
    vm: TodoDetailViewModel,
) {
    val cs = MaterialTheme.colorScheme
    val dust = LocalDust.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val shown = LocalChecklistDrag.current.preview(todoId, items)
    val doneCount = items.count { it.done }
    val progress by animateFloatAsState(
        if (items.isEmpty()) 0f else doneCount.toFloat() / items.size,
        tween(320),
        label = "detailChecklistProgress",
    )

    SectionCard(Modifier.checklistTarget(todoId), contentPadding = PaddingValues(top = 12.dp, bottom = 6.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DetailIconBadge(Icons.Outlined.Checklist, cs.primary)
            Spacer(Modifier.width(10.dp))
            Text("检查项", style = MaterialTheme.typography.titleSmall, color = cs.onSurface, modifier = Modifier.weight(1f))
            if (items.isNotEmpty()) {
                Pill("$doneCount / ${items.size}", cs.primary)
            }
        }
        if (items.isNotEmpty()) {
            val trackShape = RoundedCornerShape(50)
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .height(3.5.dp)
                    .clip(trackShape)
                    .background(cs.outlineVariant.copy(alpha = 0.45f)),
            ) {
                if (progress > 0f) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .clip(trackShape)
                            .background(Brush.horizontalGradient(listOf(cs.primary, cs.primary.copy(alpha = 0.72f)))),
                    )
                }
            }
        } else {
            Spacer(Modifier.height(6.dp))
        }
        // While an item is dragged, the list shows where it would land.
        shown.forEachIndexed { index, item ->
            key(item.id) {
                if (index > 0) RowDivider(startIndent = 52.dp)
                val connectAbove = index > 0
                val connectBelow = index < shown.lastIndex || editable
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .checklistRow(item, handle = false)
                        .slideToPlace()
                        .dissolvable(checklistKey(item.id))
                        .padding(start = 4.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DetailCheckNode(
                        checked = item.done,
                        label = item.text,
                        connectAbove = connectAbove,
                        connectBelow = connectBelow,
                        enabled = editable,
                        onToggle = { vm.toggleItem(item.id) },
                    )
                    var text by remember(item.id) { mutableStateOf(item.text) }
                    var focused by remember(item.id) { mutableStateOf(false) }
                    val dirtyText = dirtyItems[item.id]
                    LaunchedEffect(item.text, dirtyText, focused) {
                        if (!focused && dirtyText == null && text != item.text) {
                            text = item.text
                        }
                    }
                    // Emptied, the row falls back to the words the database has: a blank item would
                    // read as lost while completing still copied the old text.
                    val commitText = {
                        if (text.isBlank()) text = item.text else if (text != item.text) vm.editItem(item.id, text)
                    }
                    val itemStamp = TodoViews.checklistDisplayStamp(item)
                    val itemStampText = itemStamp?.let { TodoViews.stampLabel(it.at, today) }
                    Column(Modifier.weight(1f).padding(vertical = 9.dp)) {
                        BasicTextField(
                            value = text,
                            onValueChange = { text = it.replace("\n", ""); vm.editItem(item.id, text) },
                            readOnly = !editable,
                            textStyle = checkItemStyle.copy(
                                color = if (item.done) cs.onSurfaceVariant else cs.onSurface,
                                textDecoration = if (item.done) TextDecoration.LineThrough else null,
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { commitText() }),
                            cursorBrush = SolidColor(cs.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { f ->
                                    if (focused && !f.isFocused) commitText()
                                    focused = f.isFocused
                                },
                        )
                        if (itemStamp != null && itemStampText != null) {
                            ChecklistStampBadge(itemStamp, itemStampText, inline = false, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                    if (editable) {
                        // Quiet controls with full 48dp touch targets, so the items' words carry the row.
                        Box(
                            Modifier
                                .size(48.dp)
                                .checklistHandle(item.id)
                                .semantics { contentDescription = "拖动检查项：${item.text}" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.DragHandle,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                tint = cs.outline.copy(alpha = 0.55f),
                            )
                        }
                        IconButton(
                            onClick = {
                                // The item alone turns to dust, as a swiped todo does.
                                scope.launch {
                                    dust?.dissolve(listOf(checklistKey(item.id)), cell = with(density) { 2.5.dp.toPx() })
                                    vm.deleteItem(item.id)
                                }
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(Icons.Default.Close, "删除检查项", Modifier.size(16.dp), tint = cs.outline.copy(alpha = 0.55f))
                        }
                    }
                }
            }
        }
        if (editable) {
            if (shown.isNotEmpty()) RowDivider(startIndent = 52.dp)
            val draft = vm.newItem
            val threadColor = cs.outline.copy(alpha = 0.30f)
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(start = 4.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .width(44.dp)
                        .fillMaxHeight()
                        .heightIn(min = 48.dp)
                        .drawBehind {
                            if (shown.isNotEmpty()) {
                                val x = size.width / 2f
                                val mid = size.height / 2f
                                val r = 10.dp.toPx()
                                val gap = 3.dp.toPx()
                                drawLine(
                                    threadColor,
                                    Offset(x, 0f),
                                    Offset(x, (mid - r - gap).coerceAtLeast(0f)),
                                    strokeWidth = 1.4.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(cs.primary.copy(alpha = 0.13f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Add, null, tint = cs.primary, modifier = Modifier.size(14.dp))
                    }
                }
                Box(Modifier.weight(1f).padding(vertical = 11.dp)) {
                    if (draft.isEmpty()) Text("添加检查项", color = cs.outline, style = checkItemStyle)
                    BasicTextField(
                        value = draft,
                        onValueChange = { vm.newItem = it.replace("\n", "") },
                        textStyle = checkItemStyle.copy(color = cs.onSurface),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { vm.addItem() }),
                        cursorBrush = SolidColor(cs.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** Compact 15dp check node on a whisper-soft vertical thread rail inside the detail checklist card. */
@Composable
private fun DetailCheckNode(
    checked: Boolean,
    label: String,
    connectAbove: Boolean,
    connectBelow: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotion()
    val scale by animateFloatAsState(
        if (checked) 1f else 0.90f,
        if (reducedMotion) snap() else Motion.snappy(),
        label = "detailNode",
    )
    val fill by animateColorAsState(
        if (checked) cs.primary else cs.surfaceContainerHighest.copy(alpha = 0.35f),
        if (reducedMotion) snap() else tween(200),
        label = "detailNodeFill",
    )
    val aboveColor by animateColorAsState(
        if (checked) cs.primary.copy(alpha = 0.45f) else cs.outline.copy(alpha = 0.30f),
        if (reducedMotion) snap() else tween(240),
        label = "detailThread",
    )
    val belowColor = cs.outline.copy(alpha = 0.30f)
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .width(44.dp)
            .fillMaxHeight()
            .heightIn(min = 48.dp)
            .drawBehind {
                val x = size.width / 2f
                val mid = size.height / 2f
                val r = 7.5.dp.toPx()
                val gap = 3.dp.toPx()
                val w = 1.4.dp.toPx()
                if (connectAbove) {
                    drawLine(aboveColor, Offset(x, 0f), Offset(x, (mid - r - gap).coerceAtLeast(0f)), strokeWidth = w, cap = StrokeCap.Round)
                }
                if (connectBelow) {
                    drawLine(belowColor, Offset(x, (mid + r + gap).coerceAtMost(size.height)), Offset(x, size.height), strokeWidth = w, cap = StrokeCap.Round)
                }
            }
            .semantics { contentDescription = label }
            .toggleable(checked, enabled = enabled, interactionSource = source, indication = LocalIndication.current, role = Role.Checkbox) { onToggle() },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(15.dp)
                .scale(scale)
                .clip(CheckNodeShape)
                .background(fill)
                .border(if (checked) 0.dp else 1.4.dp, cs.outline, CheckNodeShape),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                checked,
                enter = if (reducedMotion) EnterTransition.None else scaleIn(Motion.snappy()) + fadeIn(tween(Motion.SHORT)),
                exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(Motion.SHORT)),
            ) {
                Icon(Icons.Rounded.Check, null, tint = cs.onPrimary, modifier = Modifier.size(10.dp))
            }
        }
    }
}

@Composable
private fun RecordCard(t: Todo, source: Todo?, onOpenSource: () -> Unit, onUndo: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    SectionCard(contentPadding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DetailIconBadge(Icons.Outlined.TaskAlt, cs.primary)
            Column(Modifier.weight(1f)) {
                Text("完成于 " + Dates.dateTime(t.completedAt!!), style = MaterialTheme.typography.titleSmall.merge(NumberStyle))
                t.planDate?.let { Text("本期计划日 $it", style = MaterialTheme.typography.bodySmall.merge(NumberStyle), color = cs.onSurfaceVariant) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            when {
                source == null -> "来源的重复待办已被永久删除。"
                else -> "来自重复待办「${source.title}」。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onUndo, shape = RoundedCornerShape(50)) { Text("撤销这一期") }
            if (source != null && source.deletedAt == null) {
                TextButton(onClick = onOpenSource) { Text("查看重复待办") }
            }
        }
    }
}

// ---------------------------------------------------------------- repeat editor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepeatDialog(
    current: RepeatRule?,
    plan: LocalDate,
    occurrenceCount: Int,
    onDismiss: () -> Unit,
    onSave: (RepeatRule?) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val indigo = if (dark) Color(0xFFB39EE8) else Color(0xFF6A52B3)
    val confirmInk = contrastingInkOn(indigo)
    val holidayTable by LocalContainer.current.holidays.table.collectAsStateWithLifecycle()

    val lunar = remember(plan) { com.nlf.calendar.Solar.fromYmd(plan.year, plan.monthValue, plan.dayOfMonth).lunar }
    var type by rememberSaveable { mutableStateOf(current?.type ?: RepeatType.DAILY) }
    var interval by rememberSaveable { mutableStateOf((current?.interval ?: 1).toString()) }
    var unit by rememberSaveable { mutableStateOf(current?.unit ?: IntervalUnit.DAY) }
    var weekdays by rememberSaveable {
        mutableStateOf(current?.weekdays?.takeIf { it.isNotEmpty() } ?: listOf(plan.dayOfWeek.value))
    }
    var day by rememberSaveable {
        mutableStateOf((current?.day?.takeIf { current.type != RepeatType.LUNAR_YEARLY } ?: plan.dayOfMonth).toString())
    }
    var month by rememberSaveable {
        mutableStateOf((current?.month?.takeIf { current.type == RepeatType.YEARLY } ?: plan.monthValue).toString())
    }
    var lunarMonth by rememberSaveable {
        mutableStateOf(if (current?.type == RepeatType.LUNAR_YEARLY) current.month else kotlin.math.abs(lunar.month))
    }
    var lunarDay by rememberSaveable {
        mutableStateOf(if (current?.type == RepeatType.LUNAR_YEARLY) current.day else lunar.day)
    }
    var end by rememberSaveable {
        mutableStateOf(
            when {
                current?.count != null -> "count"
                current?.untilDate != null -> "until"
                else -> "none"
            },
        )
    }
    var count by rememberSaveable { mutableStateOf((current?.count ?: 10).toString()) }
    var until by rememberSaveable { mutableStateOf(current?.untilDate ?: plan.plusMonths(1).toString()) }
    var picking by remember { mutableStateOf(false) }

    fun build(): RepeatRule = RepeatRule(
        type = type,
        interval = interval.toIntOrNull() ?: 0,
        unit = unit,
        weekdays = if (type == RepeatType.WEEKLY) weekdays.sorted() else emptyList(),
        month = when (type) {
            RepeatType.YEARLY -> month.toIntOrNull() ?: 0
            RepeatType.LUNAR_YEARLY -> lunarMonth
            else -> 1
        },
        day = when (type) {
            RepeatType.MONTHLY_DAY, RepeatType.YEARLY -> day.toIntOrNull() ?: 0
            RepeatType.LUNAR_YEARLY -> lunarDay
            else -> 1
        },
        untilDate = until.takeIf { end == "until" },
        count = count.toIntOrNull()?.takeIf { end == "count" } ?: if (end == "count") 0 else null,
        countBase = current?.countBase ?: 0,
    )

    val candidate = remember(type, interval, unit, weekdays, month, day, lunarMonth, lunarDay, end, count, until, current) {
        build()
    }
    val validationError = remember(candidate, plan, occurrenceCount, holidayTable) {
        runCatching { Recurrence.validate(candidate, plan, occurrenceCount, holidayTable) }
            .exceptionOrNull()?.message
    }
    val subtitleText = if (validationError != null) {
        "请修正规则：$validationError"
    } else {
        "当前规则：${Recurrence.describe(candidate)}"
    }

    GlassSheet(onDismissRequest = onDismiss, accent = indigo) {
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
                title = "重复",
                subtitle = subtitleText,
                icon = Icons.Outlined.Repeat,
                accent = indigo,
                closeDescription = "关闭",
                onClose = dismiss,
            )

            SheetGroupCard {
                Text(
                    "重复频率",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    RepeatType.entries.forEach { rt ->
                        SelectionPill(
                            label = rt.label,
                            selected = type == rt,
                            onClick = { type = rt },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                RowDivider(startIndent = 0.dp)
                Spacer(Modifier.height(12.dp))

                AnimatedContent(
                    targetState = type,
                    transitionSpec = {
                        (fadeIn(tween(Motion.SHORT)) togetherWith fadeOut(tween(Motion.SHORT))) using
                            SizeTransform(clip = false) { _, _ -> Motion.soft() }
                    },
                    label = "repeatTypeParams",
                ) { activeType ->
                    when (activeType) {
                        RepeatType.DAILY -> NumberStepperLine(
                            prefix = "每",
                            value = interval,
                            suffix = "天",
                            range = 1..999,
                            onChange = { interval = it },
                        )
                        RepeatType.WEEKLY -> FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            (1..7).forEach { d ->
                                SelectionPill(
                                    label = "周" + Recurrence.WEEK_NAMES[d - 1],
                                    selected = d in weekdays,
                                    onClick = { weekdays = if (d in weekdays) weekdays - d else weekdays + d },
                                )
                            }
                        }
                        RepeatType.MONTHLY_DAY -> NumberStepperLine(
                            prefix = "每月",
                            value = day,
                            suffix = "号（小月落到月末）",
                            range = 1..31,
                            onChange = { day = it },
                        )
                        RepeatType.MONTHLY_LAST -> Text(
                            "每月的最后一天自动排期",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                        )
                        RepeatType.YEARLY -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumberStepperLine(
                                prefix = "每年",
                                value = month,
                                suffix = "月",
                                range = 1..12,
                                onChange = { month = it },
                            )
                            NumberStepperLine(
                                prefix = "第",
                                value = day,
                                suffix = "日",
                                range = 1..31,
                                onChange = { day = it },
                            )
                        }
                        RepeatType.WORKDAY -> Text(
                            "按法定节假日和调休判断，缺少某年数据时按周一到周五。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                        )
                        RepeatType.AFTER_COMPLETION -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NumberStepperLine(
                                prefix = "完成后",
                                value = interval,
                                suffix = "",
                                range = 1..999,
                                onChange = { interval = it },
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                IntervalUnit.entries.forEach { u ->
                                    SelectionPill(
                                        label = u.label,
                                        selected = unit == u,
                                        onClick = { unit = u },
                                    )
                                }
                            }
                        }
                        RepeatType.LUNAR_YEARLY -> LunarMonthDayPicker(
                            selectedMonth = lunarMonth,
                            selectedDay = lunarDay,
                            onSelectMonth = { lunarMonth = it },
                            onSelectDay = { lunarDay = it },
                        )
                    }
                }
            }

            SheetGroupCard {
                Text(
                    "结束条件",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    SelectionPill("不结束", selected = end == "none", onClick = { end = "none" })
                    SelectionPill(
                        label = if (end == "until") "至 $until" else "截止某日",
                        selected = end == "until",
                        tabular = end == "until",
                        onClick = {
                            end = "until"
                            picking = true
                        },
                    )
                    SelectionPill("共 N 次", selected = end == "count", onClick = { end = "count" })
                }

                AnimatedVisibility(
                    visible = end == "until",
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(Motion.SHORT)),
                ) {
                    Text(
                        Deadline.label(LocalDate.parse(until), rememberDeadlineNow()),
                        style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }

                AnimatedVisibility(
                    visible = end == "count",
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(Motion.SHORT)),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NumberStepperLine(
                            prefix = "共",
                            value = count,
                            suffix = "次（完成和跳过都算）",
                            range = 1..9999,
                            onChange = { count = it },
                        )
                        current?.let {
                            Text(
                                "从设置重复时开始计数，目前已执行 ${Recurrence.executed(it, occurrenceCount)} 次",
                                style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = validationError != null,
                enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                exit = shrinkVertically(Motion.soft()) + fadeOut(tween(Motion.SHORT)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(cs.error.copy(alpha = if (dark) 0.16f else 0.08f))
                        .border(0.65.dp, cs.error.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = cs.error,
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (current != null) {
                    val stopRepeatSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .pressScale(stopRepeatSource, 0.96f)
                            .clip(pillShape)
                            .background(cs.error.copy(alpha = if (dark) 0.16f else 0.09f))
                            .border(0.75.dp, cs.error.copy(alpha = 0.36f), pillShape)
                            .clickable(
                                interactionSource = stopRepeatSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                            ) { runAfterHide { onSave(null) } }
                            .padding(horizontal = 15.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "不再重复",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.error,
                            maxLines = 1,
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
                        maxLines = 1,
                    )
                }

                val saveSource = remember { MutableInteractionSource() }
                Button(
                    onClick = {
                        if (validationError == null) {
                            runAfterHide { onSave(candidate) }
                        }
                    },
                    enabled = validationError == null,
                    interactionSource = saveSource,
                    shape = pillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = indigo,
                        contentColor = confirmInk,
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
                        maxLines = 1,
                    )
                }
            }
        }
    }

    if (picking) {
        DatePickDialog(
            initial = LocalDate.parse(until),
            minDate = plan,
            maxDate = null,
            onDismiss = { picking = false },
            onPick = {
                until = it.toString()
                picking = false
            },
        )
    }
}

/**
 * Clean dual-band capsule picker for lunar month (正月..腊月) and lunar day (初一..三十),
 * completely eliminating the two 30-item nested `DropdownMenu` popups.
 */
@Composable
private fun LunarMonthDayPicker(
    selectedMonth: Int,
    selectedDay: Int,
    onSelectMonth: (Int) -> Unit,
    onSelectDay: (Int) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "农历月份",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = cs.onSurfaceVariant,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            (1..12).forEach { m ->
                SelectionPill(
                    label = ChineseCalendar.lunarMonthName(m),
                    selected = selectedMonth == m,
                    onClick = { onSelectMonth(m) },
                )
            }
        }
        Text(
            "农历日期",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = cs.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            (1..30).forEach { d ->
                SelectionPill(
                    label = ChineseCalendar.lunarDayName(d),
                    selected = selectedDay == d,
                    onClick = { onSelectDay(d) },
                )
            }
        }
    }
}

@Composable
private fun NumberStepperLine(
    prefix: String,
    value: String,
    suffix: String,
    range: IntRange,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val parsed = value.toIntOrNull()
    val invalid = parsed == null || parsed !in range

    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (prefix.isNotEmpty()) {
            Text(prefix, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
        }
        val decEnabled = (parsed ?: range.first) > range.first
        val decSource = remember { MutableInteractionSource() }
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(
                    enabled = decEnabled,
                    interactionSource = decSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                ) {
                    val next = ((parsed ?: (range.first + 1)) - 1).coerceIn(range)
                    onChange(next.toString())
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .pressScale(decSource, 0.90f)
                    .clip(CircleShape)
                    .background(cs.onSurface.copy(alpha = if (dark) 0.10f else 0.06f))
                    .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.6f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Remove,
                    contentDescription = "减少",
                    tint = if (decEnabled) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        OutlinedTextField(
            value = value,
            onValueChange = { v -> onChange(v.filter(Char::isDigit).take(4)) },
            singleLine = true,
            isError = invalid,
            shape = FieldShape,
            colors = glassFieldColors(),
            textStyle = LocalTextStyle.current.merge(NumberStyle).copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(84.dp),
        )

        val incEnabled = (parsed ?: 0) < range.last
        val incSource = remember { MutableInteractionSource() }
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(
                    enabled = incEnabled,
                    interactionSource = incSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                ) {
                    val next = ((parsed ?: 0) + 1).coerceIn(range)
                    onChange(next.toString())
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .pressScale(incSource, 0.90f)
                    .clip(CircleShape)
                    .background(cs.onSurface.copy(alpha = if (dark) 0.10f else 0.06f))
                    .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.6f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "增加",
                    tint = if (incEnabled) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        if (suffix.isNotEmpty()) {
            Text(
                suffix,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
