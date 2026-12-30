package com.assetboard.ui.todo

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewModelScope
import com.assetboard.AppContainer
import com.assetboard.data.EditorHandle
import com.assetboard.data.Epoch
import com.assetboard.data.ExtractPlacement
import com.assetboard.data.InlineItem
import com.assetboard.data.PendingText
import com.assetboard.data.TimeChange
import com.assetboard.data.Todo
import com.assetboard.data.TodoData
import com.assetboard.data.TodoDraft
import com.assetboard.data.TodoKind
import com.assetboard.data.UndoOutcome
import com.assetboard.domain.Habit
import com.assetboard.domain.HabitDay
import com.assetboard.domain.todo.TodoViews
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.components.UndoEvent
import com.assetboard.ui.components.UndoMessages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/** A snackbar message, optionally with a 5-second undo. */
typealias TodoEvent = UndoEvent

/** What a todo gathered from others is called until it is named; its edit starts with the title blank. */
internal const val GATHERED_TITLE = "新待办"

/** Actions shared by the todo screens. Every write carries the epoch bound at creation. */
class TodoViewModel(private val container: AppContainer) : ActionViewModel(container) {
    private val repo = container.todos
    val data: StateFlow<TodoData?> = repo.data
    private val _events = MutableSharedFlow<TodoEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<TodoEvent> = _events
    /** A completion record whose source cannot be restored: ask before deleting only the record. */
    val confirmRecord = MutableStateFlow<Todo?>(null)
    val missed get() = container.reminders.missed

    /**
     * Set when completing an overdue repeating todo advances its next period onto today: lets the
     * row offer a subtle one-tap "跳过今日" pill so users never feel forced to check twice in one day.
     */
    private val _advancedToTodayId = MutableStateFlow<String?>(null)
    val advancedToTodayId: StateFlow<String?> = _advancedToTodayId.asStateFlow()

    /**
     * Live in-memory draft for an open [TodoInlineEditor], surviving 600dp foldable layout
     * switches and flushing safely through [container.editors] before any cloud sync or restore.
     */
    val inlineDrafts: MutableMap<String, Pair<String, List<InlineItem>>> = ConcurrentHashMap()
    private val flushedSnapshots = ConcurrentHashMap<String, Pair<String, List<InlineItem>>>()

    private val inlineEditorHandle = object : EditorHandle {
        override fun pendingForRestore(): PendingText? {
            val (todoId, draft) = inlineDrafts.entries.firstOrNull { (id, current) ->
                flushedSnapshots[id] != current
            } ?: return null
            return PendingText.TodoInline(todoId, draft.first, draft.second)
        }

        override fun flushedByRestore(id: String?, newRev: Long?) {
            if (id != null && newRev != null) {
                inlineDrafts[id]?.let { flushedSnapshots[id] = it }
            }
        }
    }

    init {
        container.editors.add(inlineEditorHandle)
        viewModelScope.launch(Dispatchers.IO) {
            repo.data.filterNotNull().collect { d ->
                runCatching { container.calendar.syncWith(d) }
                val adv = _advancedToTodayId.value
                if (adv != null) {
                    val row = d.todoById[adv]
                    if (row == null || !TodoViews.isOpen(row) || row.planDate != repo.today().toString()) {
                        _advancedToTodayId.value = null
                    }
                }
            }
        }
    }

    private fun short(t: Todo) = "「" + t.title.take(14) + (if (t.title.length > 14) "…" else "") + "」"

    fun toggle(t: Todo) = if (TodoViews.isOpen(t)) complete(t) else uncomplete(t)

    fun habitsOn(date: LocalDate): Flow<HabitDay> = container.habits.observeDay(date)

    fun habitStreaks(date: LocalDate): Flow<Map<String, Int>> = container.habits.observeStreaksUpTo(date)

    /** The habits checked off from today on, in order. */
    val activeHabits: Flow<List<Habit>> = container.habits.observeActive()

    fun toggleHabit(h: Habit, date: LocalDate) = action { container.habits.toggle(h, date) }

    fun toggleHabitSkip(h: Habit) = action { container.habits.toggleSkip(h) }

    fun addHabit(label: String, icon: String, color: Long, rubric: String, onDone: () -> Unit = {}) =
        action(onDone) { container.habits.add(label, icon, color, rubric) }

    fun updateHabit(key: String, label: String, icon: String, color: Long, rubric: String, onDone: () -> Unit = {}) =
        action(onDone) { container.habits.update(key, label, icon, color, rubric) }

    fun reorderHabits(keys: List<String>) = action { container.habits.reorder(keys) }

    fun removeHabit(key: String, onDone: () -> Unit = {}) = action(onDone) { container.habits.remove(key) }

    fun toggleChecklist(itemId: String) = action { repo.toggleChecklist(itemId) }

    fun deleteChecklistItem(itemId: String) = action {
        val item = repo.deleteChecklistItem(itemId) ?: return@action
        _events.tryEmit(TodoEvent("已删除检查项「${item.text.take(14)}」") { repo.restoreChecklistItem(item) })
    }

    fun complete(t: Todo) = action {
        val today = repo.today()
        val wasOverdueRepeat = t.kind == TodoKind.REPEAT_SOURCE &&
            TodoViews.parse(t.planDate)?.isBefore(today) == true
        val logged = repo.complete(t.id, t.stateSeq)
        val next = if (wasOverdueRepeat) repo.todo(t.id) else null
        val landedOnToday = next != null && TodoViews.isOpen(next) && next.planDate == today.toString()
        if (landedOnToday) {
            _advancedToTodayId.value = t.id
        } else if (_advancedToTodayId.value == t.id) {
            _advancedToTodayId.value = null
        }
        val msg = if (landedOnToday) {
            "已完成 ${short(t)} · 已推进至今日期次"
        } else {
            "已完成 ${short(t)}"
        }
        _events.tryEmit(
            TodoEvent(msg) {
                _advancedToTodayId.value = null
                if (repo.uncomplete(logged) == UndoOutcome.NEEDS_CONFIRM) confirmRecord.value = repo.todo(logged)
            },
        )
    }

    fun dismissAdvancedTodayHint(id: String) {
        if (_advancedToTodayId.value == id) _advancedToTodayId.value = null
    }

    fun uncomplete(t: Todo) = action {
        if (repo.uncomplete(t.id) == UndoOutcome.NEEDS_CONFIRM) confirmRecord.value = t
    }

    fun confirmDeleteRecord() {
        val t = confirmRecord.value ?: return
        confirmRecord.value = null
        action { repo.uncomplete(t.id, deleteOnly = true) }
    }

    fun skip(t: Todo) = action {
        if (_advancedToTodayId.value == t.id) _advancedToTodayId.value = null
        val undo = repo.skip(t.id, t.stateSeq)
        _events.tryEmit(
            TodoEvent("已跳过本期") {
                if (!repo.undoSkip(undo)) _events.tryEmit(TodoEvent("这条重复待办已经改过，无法撤销跳过"))
            },
        )
    }

    fun delete(ids: List<String>) = action {
        if (ids.isEmpty()) return@action
        val batch = repo.deleteMany(ids)
        _events.tryEmit(TodoEvent(if (ids.size == 1) "已删除" else "已删除 ${ids.size} 条") { repo.restoreBatch(batch) })
    }

    fun setImportant(t: Todo, important: Boolean) = action { repo.setImportant(t.id, important) }

    fun reschedule(ids: List<String>, date: LocalDate?, someday: Boolean, time: TimeChange = TimeChange.Keep) = action { repo.reschedule(ids, date, someday, time) }

    fun inlineDraft(id: String): Pair<String, List<InlineItem>>? = inlineDrafts[id]

    fun updateInlineDraft(id: String, title: String, items: List<InlineItem>) {
        inlineDrafts[id] = title to items
    }

    fun discardInlineDraft(id: String) {
        inlineDrafts.remove(id)
        flushedSnapshots.remove(id)
    }

    /** An edit in place has ended: its title and checklist in one write. */
    fun saveInline(
        id: String,
        title: String,
        items: List<InlineItem>,
        doneNewIndices: Set<Int> = emptySet(),
    ) {
        discardInlineDraft(id)
        action {
            repo.editInline(id, title, items)
            if (doneNewIndices.isNotEmpty()) {
                val keptIndices = items.mapIndexedNotNull { idx, it ->
                    if (it.text.trim().isNotEmpty()) idx else null
                }
                val targetKeptPositions = keptIndices.mapIndexedNotNull { keptPos, origIdx ->
                    if (origIdx in doneNewIndices) keptPos else null
                }.toSet()
                if (targetKeptPositions.isNotEmpty()) {
                    val saved = repo.loadOnce().checklistByTodo[id].orEmpty().sortedBy { it.sortOrder }
                    for (pos in targetKeptPositions) {
                        val created = saved.getOrNull(pos) ?: continue
                        if (!created.done) repo.toggleChecklist(created.id)
                    }
                }
            }
        }
    }

    /** Commits any remaining live inline drafts when the screen or ViewModel leaves. */
    fun flushAllInlineDrafts() {
        if (inlineDrafts.isEmpty()) return
        val pending = inlineDrafts.toMap()
        inlineDrafts.clear()
        flushedSnapshots.clear()
        val currentEpoch: Epoch = epoch
        container.appScope.launch(currentEpoch) {
            for ((id, draft) in pending) {
                runCatching { repo.editInline(id, draft.first, draft.second) }
            }
        }
    }

    /** The batches of todos just gathered, by the todo made from them, while it can still be undone. */
    private val gathered = mutableMapOf<String, String>()

    /**
     * [ids] as the checklist of one new todo; [onMade] gets it, to edit in place. Undo (the
     * snackbar's, or [ungather] from the editor while it is open) brings them back.
     */
    fun gather(ids: List<String>, onMade: (String) -> Unit) = action {
        if (ids.isEmpty()) return@action
        val (id, batch) = repo.gather(ids, GATHERED_TITLE)
        gathered[id] = batch
        onMade(id)
        _events.tryEmit(TodoEvent("${ids.size} 条已变成新待办的检查项") { ungatherNow(id) })
    }

    /** Takes back the gathering that made [id]: it goes, and the todos it was made of come back. */
    fun ungather(id: String) = action { ungatherNow(id) }

    private suspend fun ungatherNow(id: String) {
        val batch = gathered.remove(id) ?: return
        repo.ungather(id, batch)
    }

    /** [ids] join [target]'s checklist; undo brings them back as todos. */
    fun mergeInto(target: Todo, ids: List<String>) = action {
        val (items, batch) = repo.mergeInto(target.id, ids)
        _events.tryEmit(TodoEvent("${items.size} 条已并入${short(target)}的检查项") { repo.unmerge(target.id, items, batch) })
    }

    /** The checklists of [ids] become todos of their own; undo puts them back. */
    fun dissolve(ids: List<String>) = action {
        val (made, batch) = repo.dissolve(ids)
        _events.tryEmit(TodoEvent("已解散成 ${made.size} 条待办") { repo.undissolve(made, batch) })
    }

    fun move(ids: List<String>, listId: String?) = action { repo.moveMany(ids, listId) }

    fun reorder(ids: List<String>) = action { repo.reorder(ids) }

    fun place(ids: List<String>, moved: List<String>, sectionId: String?) = action { repo.place(ids, moved, sectionId) }

    fun moveChecklist(itemId: String, into: String, before: String?) = action {
        val undo = repo.moveChecklistItem(itemId, into, before) ?: return@action
        _events.tryEmit(TodoEvent("已移动检查项") { repo.undoChecklistMove(undo) })
    }

    /** A checklist item dragged out of its todo becomes a todo of its own. */
    fun extractChecklistItem(itemId: String, placement: ExtractPlacement? = null) = action {
        val extract = repo.extractChecklistItem(itemId, placement) ?: return@action
        _events.tryEmit(TodoEvent("「${extract.item.text.take(14)}」已变成独立待办") { repo.undoExtract(extract) })
    }

    /** [onResult] hears whether the todo was written; a failure also shows the error. */
    fun quickAdd(draft: TodoDraft, onResult: (saved: Boolean) -> Unit = {}) = action {
        try {
            repo.create(draft)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onResult(false)
            throw e
        }
        onResult(true)
    }

    fun createList(name: String, onCreated: (String) -> Unit) = action {
        val id = repo.createList(name)
        // Navigation rejects missing lists. Wait for Room's emission before selecting the new id.
        data.first { it?.listById?.containsKey(id) == true }
        onCreated(id)
    }
    fun updateList(id: String, name: String, notes: String, deadline: LocalDate?) = action { repo.updateList(id, name, notes, deadline) }
    fun setArchived(id: String, archived: Boolean) = action { repo.setArchived(id, archived) }
    fun moveList(id: String, delta: Int) = action { repo.moveList(id, delta) }
    fun reorderLists(ids: List<String>) = action { repo.reorderLists(ids) }

    fun deleteList(id: String, onDone: () -> Unit) = action {
        val batch = repo.deleteList(id)
        onDone()
        _events.tryEmit(TodoEvent("清单已移到回收站") { repo.restoreBatch(batch) })
    }

    fun createSection(listId: String, name: String) = action { repo.createSection(listId, name) }
    fun renameSection(id: String, name: String) = action { repo.renameSection(id, name) }
    fun moveSection(id: String, delta: Int) = action { repo.moveSection(id, delta) }

    fun deleteSection(id: String) = action {
        val batch = repo.deleteSection(id)
        _events.tryEmit(TodoEvent("分区已移到回收站") { repo.restoreBatch(batch) })
    }

    fun undo(e: TodoEvent) {
        val u = e.undo ?: return
        action { u() }
    }

    fun clearMissed() = container.reminders.clearMissed()

    override fun onCleared() {
        flushAllInlineDrafts()
        container.editors.remove(inlineEditorHandle)
        super.onCleared()
    }
}

/** Shows [TodoViewModel.events]; undo stays offered for [com.assetboard.ui.components.UNDO_MS]. */
@Composable
fun TodoSnackbars(vm: TodoViewModel, host: SnackbarHostState) = UndoMessages(vm.events, host, vm::undo)
