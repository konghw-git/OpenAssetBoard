package com.assetboard.ui.week

import com.assetboard.domain.AppClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.assetboard.AppContainer
import com.assetboard.data.AppendResult
import com.assetboard.data.DiaryEntry
import com.assetboard.data.Note
import com.assetboard.data.NoteTopic
import com.assetboard.data.SourceRef
import com.assetboard.data.TodoDraft
import com.assetboard.data.WeekSession
import com.assetboard.data.WeeklyDraft
import com.assetboard.data.WeeklyReview
import com.assetboard.data.Weeks
import com.assetboard.data.ai.AiException
import com.assetboard.domain.AiAction
import com.assetboard.domain.AiEdit
import com.assetboard.domain.DocKind
import com.assetboard.domain.Money
import com.assetboard.domain.WeekStats
import com.assetboard.domain.health.Health
import com.assetboard.domain.todo.TodoViews
import com.assetboard.ui.ActionViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import java.time.LocalDate

/** A message after an extract, with the note to open when there is one. */
data class WeekMessage(val text: String, val noteId: String? = null)

enum class WeekAiSource(val label: String) {
    ACTIVITY("日记天数、习惯和待办完成数"), WEIGHT("体重变化"), MONEY("净资产变动"),
    DIARY("日记摘录（每天最多 280 字）"), TODOS("已完成的待办标题"),
}

/**
 * One week's review page: the week in numbers (worked out on opening), its seven diary days,
 * the notes taken from it, and the review text, which saves itself like a diary entry. The page
 * can step to the week before or after; the week shown is kept in [handle].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WeekViewModel(private val container: AppContainer, private val handle: SavedStateHandle) : ActionViewModel(container) {
    private val weeks = container.weeks
    private val notes = container.notes

    private val _start = MutableStateFlow(
        Weeks.start(handle.get<String>(KEY_START)?.takeIf { it.isNotEmpty() }?.let(LocalDate::parse) ?: today()),
    )
    val start: StateFlow<LocalDate> = _start.asStateFlow()
    private val _session = MutableStateFlow<WeekSession?>(null)
    val session: StateFlow<WeekSession?> = _session.asStateFlow()
    val stats = MutableStateFlow<WeekStats?>(null)
    val messages = MutableSharedFlow<WeekMessage>(extraBufferCapacity = 4)
    val nextTodoDate = handle.getStateFlow<String?>("next_todo_date", null)
    val nextTodoTitle = handle.getStateFlow("next_todo_title", "")
    private val _creatingTodo = MutableStateFlow(false)
    val creatingTodo = _creatingTodo.asStateFlow()
    val aiBusy = MutableStateFlow<AiAction?>(null)
    val aiPreview = MutableStateFlow("")
    val aiStatus = MutableStateFlow("正在汇总本周记录…")
    val needAiSetup = MutableSharedFlow<AiAction>(extraBufferCapacity = 1)
    val canUndoAi = MutableStateFlow(false)
    private var aiUndoSnapshot: Pair<WeekSession, String>? = null
    private var aiJob: Job? = null

    fun cancelAi() { aiJob?.cancel() }
    /** Where the page goes once nothing can be lost on the way. */
    sealed interface Leave {
        data object Back : Leave
        data class Week(val start: LocalDate) : Leave
        data class Diary(val date: LocalDate) : Leave
    }

    /** A way out the user took while the text could neither be saved nor drafted: asked before it is dropped. */
    val unsavedLeave = MutableStateFlow<Leave?>(null)

    val review: StateFlow<WeeklyReview?> = _start.flatMapLatest { weeks.observe(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val drafts: StateFlow<List<WeeklyDraft>> = _start.flatMapLatest { weeks.observeDrafts(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val days: StateFlow<List<DiaryEntry>> = _start.flatMapLatest { container.diary.observeBetween(it, it.plusDays(6)) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val taken: StateFlow<List<Note>> = _start.flatMapLatest { notes.observeFromWeek(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val allNotes: StateFlow<List<Note>> = notes.observeNotes().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val topics: StateFlow<List<NoteTopic>> = notes.observeTopics().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val saveScope: CoroutineScope = container.appScope + epoch
    private var statusJob: Job? = null
    private var leaving: Job? = null

    init {
        open(_start.value)
    }

    fun today(): LocalDate = TodoViews.localDate(AppClock.millis())

    fun planNextTodo() {
        // Reading an old review still schedules a future action.
        if (nextTodoDate.value == null) handle["next_todo_date"] = Weeks.start(today()).plusWeeks(1).toString()
    }

    fun setTodoTitle(title: String) { handle["next_todo_title"] = title }
    fun setTodoDate(date: LocalDate) { handle["next_todo_date"] = date.toString() }

    fun dismissNextTodo() {
        if (_creatingTodo.value) return
        handle.set<String?>("next_todo_date", null)
        handle["next_todo_title"] = ""
    }

    fun createNextTodo() {
        val day = nextTodoDate.value?.let(LocalDate::parse) ?: return
        val title = nextTodoTitle.value.trim()
        if (title.isEmpty() || _creatingTodo.value) return
        _creatingTodo.value = true
        action(onSuccess = {
            _creatingTodo.value = false
            dismissNextTodo()
            messages.tryEmit(WeekMessage("待办已安排在 $day"))
        }, onFailure = { _creatingTodo.value = false }) {
            container.todos.create(TodoDraft(title, planDate = day))
        }
    }

    /** Steps to the week starting [to], saving this one first. */
    fun go(to: LocalDate) = leave(Leave.Week(Weeks.start(to))) { open(Weeks.start(to)) }

    /** Back to the diary tab, or the page before: the review is saved first either way. */
    fun leave(target: Leave, go: (Leave) -> Unit) {
        val s = _session.value ?: return go(target)
        leaving?.cancel()
        leaving = viewModelScope.launch {
            // On the save scope, so the save lands even if this screen goes away meanwhile.
            val saved = saveScope.async { s.saveBeforeLeaving() }.await()
            when {
                saved -> {
                    s.close()
                    go(target)
                }
                s.status.value == WeekSession.Status.UNSAVED -> unsavedLeave.value = target
                // A restore holds the gate and collects this text itself; otherwise a save is behind.
                else -> messages.emit(WeekMessage(if (container.gate.frozen.value) "正在恢复数据，请稍后再离开" else "刚才的输入还没写完，请停手片刻再离开"))
            }
        }
    }

    private fun open(start: LocalDate) {
        if (_start.value != start) cancelAi()
        statusJob?.cancel()
        _start.value = start
        handle[KEY_START] = start.toString()
        _session.value = null
        stats.value = null
        launchBound {
            val s = WeekSession(weeks, start, saveScope)
            s.open(weeks.reviewOf(start))
            if (_start.value != start) return@launchBound
            _session.value = s
            statusJob = launchBound { watch(s) }
        }
        launchBound { loadStats(start) }
    }

    private suspend fun loadStats(start: LocalDate) {
        val end = start.plusDays(6)
        val diaries = container.diary.observeBetween(start, end).first().filter { it.body.isNotBlank() }.map { LocalDate.parse(it.date) }
        val checks = container.db.habitDao().all()
        val todos = container.todos.loadOnce().todos
        val weights = container.db.healthDao().all()
        val ledger = container.repository.loadOnce()
        val habits = container.habits.observeAll().first()
        val s = WeekStats.of(start, today(), diaries, checks, todos, weights, ledger, AppClock.millis(), allHabits = habits)
        if (_start.value == start) stats.value = s
    }

    /** The session's messages and status together: both end with the status job, on reload or on leaving. */
    private suspend fun watch(s: WeekSession): Unit = coroutineScope {
        launch { s.messages.collect { messages.emit(WeekMessage(it)) } }
        s.status.collect { st ->
            // The text went into a draft: reload the week from the database.
            if (st == WeekSession.Status.ENDED && _session.value === s) {
                s.close()
                open(s.weekStart)
            }
        }
    }

    fun onInput(text: String) {
        aiUndoSnapshot = null
        canUndoAi.value = false
        _session.value?.onInput(text)
    }

    fun undoAi() {
        val (s, before) = aiUndoSnapshot ?: return
        if (_session.value !== s) return
        aiUndoSnapshot = null
        canUndoAi.value = false
        s.onInput(before)
        saveScope.launch { s.saveNow() }
        messages.tryEmit(WeekMessage("已撤销 AI 修改"))
    }

    private val sourcesKey = "week_ai_sources_" + container.profile.id

    fun lastSources(): Set<WeekAiSource> {
        val stored = container.settings.string(sourcesKey)?.split(",") ?: return setOf(WeekAiSource.ACTIVITY)
        return WeekAiSource.entries.filterTo(mutableSetOf()) { it.name in stored }
    }

    fun generate(sources: Set<WeekAiSource>) {
        container.settings.putString(sourcesKey, sources.joinToString(",") { it.name })
        runAi(AiAction.GENERATE, sources)
    }

    fun runAi(kind: AiAction, sources: Set<WeekAiSource> = emptySet()) {
        val s = _session.value ?: return
        if (s.status.value != WeekSession.Status.READY || aiBusy.value != null) return
        val before = s.text.value
        if (kind != AiAction.GENERATE && before.isBlank()) {
            messages.tryEmit(WeekMessage("先写点内容或点「AI 生成复盘」"))
            return
        }
        aiPreview.value = ""
        aiBusy.value = kind
        aiStatus.value = if (kind == AiAction.GENERATE) "正在汇总本周日记与数据…" else "正在润色整理…"
        aiJob = launchBound {
            try {
                suspend fun preview(partial: String) {
                    if (_session.value === s && s.text.value == before) aiPreview.value = partial
                    else aiPreview.value = ""
                }
                val out = if (kind == AiAction.GENERATE) {
                    val prompt = buildWeekPrompt(s.weekStart, before, sources)
                    aiStatus.value = if (before.isBlank()) "正在撰写本周复盘…" else "正在结合本周数据更新复盘…"
                    AiEdit.unwrap(
                        container.ai.stream(AiEdit.WEEK_SYSTEM, prompt) { preview(AiEdit.unwrap(it)) },
                    ).trim()
                } else {
                    AiEdit.editText(
                        complete = { sys, usr ->
                            preview("")
                            container.ai.stream(sys, usr) { preview(AiEdit.stripFrame(AiEdit.unwrap(it))) }
                        },
                        kind = kind,
                        doc = DocKind.WEEK,
                        text = before,
                        range = 0 until before.length,
                    )
                }
                if (_session.value !== s || s.text.value != before) {
                    messages.tryEmit(WeekMessage("复盘内容已改动，AI 结果未覆盖"))
                    return@launchBound
                }
                if (out.isBlank() || out == before) {
                    messages.tryEmit(WeekMessage("内容没有需要调整的地方"))
                    return@launchBound
                }
                aiUndoSnapshot = s to before
                canUndoAi.value = true
                s.onInput(out)
                saveScope.launch { s.saveNow() }
                messages.tryEmit(
                    WeekMessage(
                        when (kind) {
                            AiAction.GENERATE -> if (before.isBlank()) "已生成本周复盘" else "已更新本周复盘"
                            AiAction.POLISH -> "已润色本周复盘"
                            else -> "已排版本周复盘"
                        },
                    ),
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: AiException) {
                if (e.missingKey) needAiSetup.tryEmit(kind)
                else messages.tryEmit(WeekMessage("AI 处理失败：${e.message ?: "未知错误"}"))
            } catch (e: Exception) {
                messages.tryEmit(WeekMessage("AI 处理失败：${e.message ?: "未知错误"}"))
            } finally {
                aiPreview.value = ""
                aiBusy.value = null
            }
        }
    }

    private suspend fun buildWeekPrompt(weekStart: LocalDate, existing: String, sources: Set<WeekAiSource>): String {
        val end = weekStart.plusDays(6)
        if (stats.value == null && sources.any { it == WeekAiSource.ACTIVITY || it == WeekAiSource.WEIGHT || it == WeekAiSource.MONEY }) {
            loadStats(weekStart)
        }
        val st = stats.value.takeIf { start.value == weekStart }
        val completedTitles = if (WeekAiSource.TODOS !in sources) emptyList() else container.todos.loadOnce().todos
            .filter { t ->
                val doneAt = t.completedAt ?: return@filter false
                val d = TodoViews.localDate(doneAt)
                t.deletedAt == null && !d.isBefore(weekStart) && !d.isAfter(end)
            }
            .map { it.title }
            .distinct()
        val diaryLines = if (WeekAiSource.DIARY !in sources) emptyList() else container.diary.observeBetween(weekStart, end).first()
            .filter { it.body.isNotBlank() }
            .sortedBy { it.date }
            .map { e -> "【${e.date}】" + e.body.trim().take(280).replace("\n\n", "\n") }
        val statsLines = buildList {
            if (st != null && WeekAiSource.ACTIVITY in sources) {
                if (st.diaryOf > 0) add("写日记 ${st.diaryDays}/${st.diaryOf} 天")
                add("完成待办 ${st.todosDone} 项")
                st.habits.entries.filter { it.value > 0 }.takeIf { it.isNotEmpty() }?.let { list ->
                    add("习惯打卡：" + list.joinToString("、") { "${it.key.label} ${it.value}天" })
                }
            }
            if (WeekAiSource.WEIGHT in sources) st?.weightChangeG?.let { add("体重变化 ${Health.kgDelta(it)} kg") }
            if (WeekAiSource.MONEY in sources && !container.settings.hideAmounts.value) {
                st?.netWorthChange?.let { add("本周净资产变动 ${Money.format(it, signed = true)}") }
            }
        }
        return AiEdit.weekUser(
            weekLabel = "${Weeks.title(weekStart)}（${Weeks.range(weekStart)}）",
            statsLines = statsLines,
            diarySummaries = diaryLines,
            completedTitles = completedTitles,
            existing = existing,
        )
    }

    fun flush() {
        val s = _session.value ?: return
        saveScope.launch { s.saveNow() }
    }

    /** After the user copied the text: leave without saving. */
    fun leaveUnsaved(go: (Leave) -> Unit) {
        val target = unsavedLeave.value ?: return
        unsavedLeave.value = null
        _session.value?.close()
        _session.value = null
        if (target is Leave.Week) open(target.start) else go(target)
    }

    fun appendDraft(d: WeeklyDraft) = action {
        val s = _session.value ?: return@action
        val current = s.text.value
        s.onInput(if (current.isEmpty()) d.text else current.trimEnd() + "\n\n" + d.text)
        if (s.saveNow()) weeks.discardDraft(d.id)
    }

    fun discardDraft(d: WeeklyDraft) = action { weeks.discardDraft(d.id) }

    /** Saves first, so what goes to the trash is what was on screen. */
    fun delete() = action {
        val s = _session.value ?: return@action
        s.saveNow()
        val id = s.reviewId ?: return@action
        weeks.delete(id)
        s.close()
        open(s.weekStart)
        container.announce("周复盘已移到回收站")
    }

    fun extractToNew(source: SourceRef, body: String, onDone: (String) -> Unit) = action {
        onDone(notes.create(body, source))
    }

    /** Only the result is reported: an append that went into a draft or failed never reads as done. */
    fun extractAppend(source: SourceRef, note: Note, block: String) = action {
        when (val r = notes.append(note.id, block, source)) {
            AppendResult.Appended -> messages.emit(WeekMessage("已追加到《${note.title}》", note.id))
            AppendResult.SavedAsDraft -> messages.emit(WeekMessage("保存冲突，内容已存为草稿，可在笔记页处理"))
            is AppendResult.Failed -> error.value = r.reason
        }
    }

    override fun onCleared() {
        val s = _session.value
        if (s != null) saveScope.launch { s.saveNow(); s.close() }
        super.onCleared()
    }

    companion object {
        /** The route's argument and the saved week: its Monday, or any day in it. */
        const val KEY_START = "start"
    }
}
