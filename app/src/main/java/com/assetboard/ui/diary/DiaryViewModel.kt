package com.assetboard.ui.diary

import com.assetboard.domain.AppClock
import com.assetboard.domain.Habit
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.assetboard.AppContainer
import com.assetboard.data.ai.AiDayTools
import com.assetboard.data.ai.AiException
import com.assetboard.data.AppendResult
import com.assetboard.data.Countdown
import com.assetboard.data.ai.ChatTurn
import com.assetboard.data.DiaryDraft
import com.assetboard.data.DiaryEntry
import com.assetboard.data.DiarySession
import com.assetboard.data.Note
import com.assetboard.data.net.Place
import com.assetboard.data.SourceRef
import com.assetboard.data.Todo
import com.assetboard.data.WeatherResult
import com.assetboard.domain.AiAction
import com.assetboard.domain.AiAgent
import com.assetboard.domain.AiEdit
import com.assetboard.domain.DiaryFormat
import com.assetboard.domain.DocKind
import com.assetboard.domain.Mood
import com.assetboard.domain.NetWorthPoint
import com.assetboard.domain.NetWorthTrend
import com.assetboard.domain.notes.NoteMarkdownEdit
import com.assetboard.domain.todo.Recurrence
import com.assetboard.domain.todo.TodoViews
import com.assetboard.data.net.WeatherService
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import java.time.LocalDate
import java.time.YearMonth

object DiaryStreak {
    fun of(days: Set<String>, today: LocalDate): Int {
        var d = if (today.toString() in days) today else today.minusDays(1)
        var n = 0
        while (d.toString() in days) { n++; d = d.minusDays(1) }
        return n
    }
}

sealed interface WeatherUi {
    data object Idle : WeatherUi
    data object Loading : WeatherUi
    data object Failed : WeatherUi
    /** No fix and no recent location: the user picks a city. */
    data object NeedCity : WeatherUi
}

/** What an extract into a note came to, for the page's snackbar; [noteId] offers 打开. */
data class Extracted(val message: String, val noteId: String?)

/** One stocktake of the day and how net worth moved since the one before it. */
data class DayStocktake(val point: NetWorthPoint, val change: Long?)

@OptIn(ExperimentalCoroutinesApi::class)
class DiaryViewModel(
    private val container: AppContainer,
    private val handle: SavedStateHandle = SavedStateHandle(),
) : ActionViewModel(container) {
    /** The running pass and its unsaved, cumulative preview. */
    val aiBusy = MutableStateFlow<AiAction?>(null)
    val aiPreview = MutableStateFlow("")
    val aiStatus = MutableStateFlow("正在读取当天记录…")
    val needAiSetup = MutableSharedFlow<AiAction>(extraBufferCapacity = 1)
    private var aiJob: Job? = null

    fun cancelAi() { aiJob?.cancel() }
    private val diary = container.diary
    private val initialDate: LocalDate =
        handle.get<String>(KEY_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: AppClock.today()
    private val _date = MutableStateFlow(initialDate)
    val date: StateFlow<LocalDate> = _date.asStateFlow()
    private val _session = MutableStateFlow<DiarySession?>(null)
    val session: StateFlow<DiarySession?> = _session.asStateFlow()
    /** Set when the day changed under a session that has input: "已过零点 · 去今天". */
    val pastMidnight = MutableStateFlow(false)
    val weather = MutableStateFlow<WeatherUi>(WeatherUi.Idle)
    val askLocation = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /**
     * A day the user tried to go to while the open day's text could neither be saved nor drafted:
     * the page asks before that text is dropped.
     */
    val unsavedLeave = MutableStateFlow<LocalDate?>(null)

    /** The day the current session was opened on, if it was opened as "today". */
    private var openedAsToday: LocalDate? = null
    private var statusJob: Job? = null
    private var leaving: Job? = null
    private var loading: Job? = null
    private var autoWeatherTried = mutableSetOf<String>()

    /** Saves outlive the screen: the app scope plus the current epoch bound for this screen. */
    private val saveScope: CoroutineScope get() = container.appScope + epoch

    val entry: StateFlow<DiaryEntry?> = _date.flatMapLatest { diary.observe(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val drafts: StateFlow<List<DiaryDraft>> = combine(diary.observeDrafts(), _date) { all, d -> all.filter { it.date == d.toString() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val completed: StateFlow<List<Todo>> = _date.flatMapLatest { container.todos.observeCompletedOn(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val stocktakes: StateFlow<List<DayStocktake>> = combine(container.repository.ledger, _date) { l, d ->
        val series = l?.netWorthSeries().orEmpty()
        val priorDay = NetWorthTrend.priorDayBaseline(series, d)
        series.mapIndexedNotNull { i, p ->
            if (TodoViews.localDate(p.snapshot.at) != d) null
            else {
                val baseline = priorDay ?: series.getOrNull(i - 1)
                DayStocktake(p, baseline?.let { p.netWorth - it.netWorth })
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val onThisDay: StateFlow<List<DiaryEntry>> = _date.flatMapLatest { diary.observeOnThisDay(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val countdowns: StateFlow<List<Countdown>> = container.countdowns.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val holidays = container.holidays.table

    /** Live notes with something taken from this day. */
    val fromDay: StateFlow<List<Note>> = _date.flatMapLatest { container.notes.observeFromDay(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val extracted = MutableSharedFlow<Extracted>(extraBufferCapacity = 2)

    init {
        open(initialDate)
    }

    fun open(d: LocalDate) = leaveThenOpen(d, dropUnsaved = false)

    /** The user copied the text that cannot be saved and goes to [d] anyway. */
    fun dropUnsavedAndOpen(d: LocalDate) {
        unsavedLeave.value = null
        leaveThenOpen(d, dropUnsaved = true)
    }

    /**
     * Leaving a day saves it first (D4), and the old session stays on screen until that landed:
     * text that could not even go into a draft is never dropped without asking.
     */
    private fun leaveThenOpen(d: LocalDate, dropUnsaved: Boolean) {
        val old = _session.value ?: return show(d)
        leaving?.cancel()
        leaving = viewModelScope.launch {
            // On the save scope, so the save lands even if this screen goes away meanwhile.
            val saved = saveScope.async { old.saveBeforeLeaving() }.await()
            when {
                saved || dropUnsaved -> {
                    old.close()
                    show(d)
                }
                old.status.value == DiarySession.Status.UNSAVED -> unsavedLeave.value = d
                // A restore holds the gate and collects this text itself; otherwise a save is behind.
                else -> messages.emit(if (container.gate.frozen.value) "正在恢复数据，请稍后再切换日期" else "刚才的输入还没写完，请停手片刻再切换日期")
            }
        }
    }

    private fun show(d: LocalDate) {
        aiPreview.value = ""
        _date.value = d
        handle[KEY_DATE] = d.toString()
        pastMidnight.value = false
        weather.value = WeatherUi.Idle
        openedAsToday = d.takeIf { it == AppClock.today() }
        statusJob?.cancel()
        loading?.cancel()
        loading = launchBound {
            val e = diary.entryOn(d)
            val s = DiarySession(diary, d, saveScope, onCreated = { id -> fetchWeather(id, null) })
            s.open(e)
            _session.value = s
            statusJob = launchBound { watch(s) }
            if (e != null && e.body.isNotBlank() && e.weatherAt == null && autoWeatherTried.add(e.id)) fetchWeather(e.id, null)
        }
    }

    /** The session's messages and status together: both end with the status job, on reload or on leaving. */
    private suspend fun watch(s: DiarySession): Unit = coroutineScope {
        launch { s.messages.collect { messages.emit(it) } }
        launch {
            combine(diary.observe(s.date), s.text, s.status) { entry, _, status -> entry to status }
                .collect { (entry, status) ->
                    // An assistant confirmation can update this day while its clean editor stays
                    // alive in the pager. Reload through the normal leave path: input arriving
                    // after this check is saved or drafted before the old session is closed.
                    if (_session.value === s && status == DiarySession.Status.READY && !s.dirty &&
                        !container.gate.frozen.value &&
                        !s.matchesPersistedBody(entry?.id, entry?.bodyRev, entry?.body.orEmpty())
                    ) open(s.date)
                }
        }
        s.status.collect { st ->
            // The draft is written; reload the day from the database.
            if (st == DiarySession.Status.ENDED && _session.value === s) open(s.date)
        }
    }

    fun onInput(text: String) {
        _session.value?.takeIf { it.date == _date.value }?.onInput(text)
    }

    /** Leaving the page or going to the background. */
    fun leavePage(onSaved: () -> Unit, onUnsaved: () -> Unit) {
        val current = _session.value ?: return onSaved()
        leaving?.cancel()
        leaving = viewModelScope.launch {
            if (saveScope.async { current.saveBeforeLeaving() }.await()) onSaved()
            else if (current.status.value == DiarySession.Status.UNSAVED) onUnsaved()
            else messages.emit("正在保存，请稍后再返回")
        }
    }

    fun flush() {
        val s = _session.value ?: return
        saveScope.launch { s.saveNow() }
    }

    /** Coming back to the foreground: the midnight rule. */
    fun onResume() {
        val today = AppClock.today()
        val opened = openedAsToday ?: return
        if (opened == today) return
        val s = _session.value
        if (s == null || !s.touched) open(today) else pastMidnight.value = true
    }

    fun goToday() = open(AppClock.today())

    fun toggleTodayHabit(habit: Habit, displayedDate: LocalDate) =
        action { container.habits.toggle(habit, displayedDate) }

    fun toggleHabitOnDate(habit: Habit, targetDate: LocalDate) = action {
        if (targetDate == container.habits.today()) {
            container.habits.toggle(habit, targetDate)
        } else {
            container.habits.toggleOnDate(habit, targetDate)
        }
    }

    fun toggleHabitSkipOnDate(habit: Habit, targetDate: LocalDate) = action {
        if (targetDate == container.habits.today()) {
            container.habits.toggleSkip(habit)
        } else {
            container.habits.toggleSkipOnDate(habit, targetDate)
        }
    }

    fun toggleCountdownPin(id: String) = action {
        container.countdowns.togglePinned(id)
    }

    fun restoreCountdown(c: Countdown) = action {
        container.countdowns.restore(c)
    }

    suspend fun exportMonthMarkdown(ym: YearMonth): String {
        val entries = diary.observeBetween(ym.atDay(1), ym.atEndOfMonth()).first()
            .filter { it.body.isNotBlank() || it.mood != null }
        if (entries.isEmpty()) return ""
        return buildString {
            append("# ${ym.year}年${ym.monthValue}月 日记归档\n\n")
            entries.forEachIndexed { idx, e ->
                if (idx > 0) append("\n---\n\n")
                val d = runCatching { LocalDate.parse(e.date) }.getOrNull()
                val week = d?.let { Recurrence.weekName(it.dayOfWeek) }
                val mood = Mood.of(e.mood)?.let { "${it.emoji} ${it.label}" }
                val weatherText = listOfNotNull(
                    e.weatherCode?.let(WeatherService::describe),
                    if (e.tempMin != null && e.tempMax != null) "${e.tempMin.toInt()}~${e.tempMax.toInt()}°C" else null,
                    e.city,
                ).joinToString(" ").takeIf { it.isNotEmpty() }
                val headerMeta = listOfNotNull(week, mood, weatherText).joinToString(" · ")
                append("## ${e.date}")
                if (headerMeta.isNotEmpty()) append(" · $headerMeta")
                append("\n\n")
                if (e.body.isNotBlank()) {
                    append(e.body.trimEnd()).append('\n')
                }
            }
        }
    }

    fun delete(onDone: () -> Unit = {}) = action {
        val s = _session.value ?: return@action
        s.saveNow()
        val id = s.entryId ?: diary.entryOn(s.date)?.id ?: return@action
        diary.delete(id)
        open(s.date)
        onDone()
        messages.emit("日记已移到回收站")
    }

    fun appendDraft(draft: DiaryDraft, applyEdit: ((NoteMarkdownEdit.Result) -> Unit)? = null) = action {
        val s = _session.value ?: return@action
        val current = s.text.value
        val next = if (current.isEmpty()) draft.text else current.trimEnd() + "\n\n" + draft.text
        if (applyEdit != null) {
            applyEdit(NoteMarkdownEdit.Result(next, next.length, next.length))
        } else {
            s.onInput(next)
        }
        if (s.saveNow()) diary.discardDraft(draft.id)
    }

    fun discardDraft(draft: DiaryDraft) = action { diary.discardDraft(draft.id) }

    // ------------------------------------------------------------ mood and AI

    /** The open day's mood; null clears it. */
    fun setMood(mood: Mood?) {
        val d = _date.value
        action { diary.setMood(d, mood?.value) }
    }


    /** An AI edit that changed the text: what it was before, for the snackbar's 撤销. */
    val tidied = MutableSharedFlow<Tidied>(extraBufferCapacity = 4)
    private var lastTidied: Tidied? = null

    /** AI 排版: only layout and punctuation, on the selection or the whole body. */
    fun aiFormat(selStart: Int = -1, selEnd: Int = -1, applyEdit: ((NoteMarkdownEdit.Result) -> Unit)? = null) =
        aiEdit(AiAction.FORMAT, selStart, selEnd, applyEdit)

    /** AI 润色: only the wording, on the selection or the whole body. */
    fun aiPolish(selStart: Int = -1, selEnd: Int = -1, applyEdit: ((NoteMarkdownEdit.Result) -> Unit)? = null) =
        aiEdit(AiAction.POLISH, selStart, selEnd, applyEdit)

    /** AI 提炼: concise bullet summary + action items above the text/selection. */
    fun aiSummarize(selStart: Int = -1, selEnd: Int = -1, applyEdit: ((NoteMarkdownEdit.Result) -> Unit)? = null) =
        aiEdit(AiAction.SUMMARIZE, selStart, selEnd, applyEdit)

    /** Generate or update the day from its records and the latest editor text. */
    fun aiGenerate(applyEdit: ((NoteMarkdownEdit.Result) -> Unit)? = null) =
        aiEdit(AiAction.GENERATE, -1, -1, applyEdit)

    /**
     * One AI pass over the open day's text, saved at once like any typing. Tapped again with
     * nothing left to change, it offers the last 撤销 afresh while that can still undo, rather
     * than covering it with 已经很整齐了.
     */
    private fun aiEdit(
        kind: AiAction,
        selStart: Int,
        selEnd: Int,
        applyEdit: ((NoteMarkdownEdit.Result) -> Unit)? = null,
    ) {
        val s = _session.value ?: return
        if (s.status.value != DiarySession.Status.READY) return
        if (aiBusy.value != null) return
        val before = s.text.value
        val range = AiEdit.targetRange(before, selStart, selEnd)
        if (kind != AiAction.GENERATE && range.isEmpty()) {
            messages.tryEmit("先写点内容再用 AI")
            return
        }
        aiPreview.value = ""
        aiBusy.value = kind
        aiStatus.value = if (kind == AiAction.GENERATE) "正在读取当天记录…" else "正在整理文字…"
        aiJob = launchBound {
            try {
                suspend fun preview(partial: String) {
                    if (_session.value === s && s.text.value == before) aiPreview.value = partial
                    else aiPreview.value = ""
                }
                val out = when (kind) {
                    AiAction.GENERATE -> DiaryFormat.indentParagraphs(generate(s.date, before, ::preview))
                    AiAction.SUMMARIZE -> {
                        val targetText = before.substring(range)
                        val summary = AiEdit.unwrap(
                            container.ai.stream(AiEdit.SUMMARIZE_SYSTEM_NOTE, AiEdit.editUser(targetText)) {
                                preview(AiEdit.stripFrame(AiEdit.unwrap(it)))
                            },
                        ).let(AiEdit::stripFrame).trim()
                        if (summary.isBlank()) targetText else "$summary\n\n$targetText"
                    }
                    else -> AiEdit.editText({ system, user ->
                        preview("")
                        container.ai.stream(system, user) { preview(AiEdit.stripFrame(AiEdit.unwrap(it))) }
                    }, kind, DocKind.DIARY, before, range)
                }
                // Left the day while the model worked: the result must not land in a closed session.
                if (_session.value !== s) {
                    messages.tryEmit("已切换日期，AI 的结果没有应用")
                    return@launchBound
                }
                // Typed on while the model worked: what was typed wins, the reply is dropped.
                if (s.text.value != before) {
                    messages.tryEmit("文本已改动，AI 的结果没有应用")
                    return@launchBound
                }
                check(out.isNotBlank()) { "AI 没有返回正文，原文已保留" }
                val replacement = AiEdit.replace(before, range.first, range.last + 1, out)
                val after = replacement.text
                if (after == before) {
                    val last = lastTidied?.takeIf { it.session === s && it.after == before }
                    if (last != null) tidied.tryEmit(last) else messages.tryEmit(if (kind == AiAction.GENERATE && before.isNotBlank()) "没有新的内容需要补充" else unchangedText(kind))
                    return@launchBound
                }
                if (applyEdit != null) {
                    applyEdit(replacement)
                } else {
                    s.onInput(after)
                }
                saveScope.launch { s.saveNow() }
                val t = Tidied(s, before, after, if (kind == AiAction.GENERATE && before.isNotBlank()) "已更新这篇日记" else noticeText(kind))
                lastTidied = t
                tidied.tryEmit(t)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: AiException) {
                if (e.missingKey) needAiSetup.tryEmit(kind)
                else messages.tryEmit("${failedLabel(kind)}失败：${e.message ?: "未知错误"}")
            } catch (e: Exception) {
                messages.tryEmit("${failedLabel(kind)}失败：${e.message ?: "未知错误"}")
            } finally {
                aiPreview.value = ""
                aiBusy.value = null
            }
        }
    }

    /**
     * The diary agent: seed it with the day read fresh from the database and let it call the data
     * tools (everything but the notes) for whatever else it wants before writing.
     */
    private suspend fun generate(date: LocalDate, before: String, onText: suspend (String) -> Unit): String {
        val tools = dayTools.tools(date)
        val system = AiEdit.DIARY_SYSTEM + "\n\n你可以调用以下工具查数据：\n" + AiAgent.toolsDoc(tools)
        val seed = buildString {
            append(AiEdit.diaryUser(dayTools.dayFacts(date), before))
            // Small, local day records avoid several model round trips before the first word.
            val daily = mapOf("health" to "身体记录", "food" to "饮食记录", "bills" to "收支记录")
            for (tool in tools) daily[tool.name]?.let { label ->
                append("\n\n【当天$label】\n")
                append(tool.run(emptyMap()))
            }
        }
        aiStatus.value = if (before.isBlank()) "正在构思这一天的日记…" else "正在结合原文与当天记录…"
        return AiAgent.run(
            chat = { history: List<AiAgent.Turn> ->
                onText("")
                container.ai.streamChat(system, history.map { ChatTurn(it.role, it.content) }) {
                    onText(AiAgent.writingPreview(it))
                }
            },
            tools = tools,
            onTool = { aiStatus.value = "正在补充相关记录…" },
            seed = seed,
        )
    }

    /** Puts the text back as it was before [t], unless it was typed on since. */
    fun undoTidy(t: Tidied, applyEdit: ((NoteMarkdownEdit.Result) -> Unit)? = null) {
        val s = _session.value?.takeIf { it === t.session && it.text.value == t.after } ?: return
        if (lastTidied === t) lastTidied = null
        if (applyEdit != null) {
            applyEdit(NoteMarkdownEdit.Result(t.before, t.before.length, t.before.length))
        } else {
            s.onInput(t.before)
        }
        saveScope.launch { s.saveNow() }
    }

    data class Tidied(val session: DiarySession, val before: String, val after: String, val notice: String)

    private fun unchangedText(kind: AiAction) = when (kind) {
        AiAction.FORMAT -> "已经很整齐了"
        AiAction.POLISH -> "润色后没有变化"
        AiAction.SUMMARIZE -> "没有可提炼的新内容"
        AiAction.GENERATE -> "AI 没有生成内容"
    }

    private fun noticeText(kind: AiAction) = when (kind) {
        AiAction.FORMAT -> "已排版：标点、空行和段落都理好了"
        AiAction.POLISH -> "已润色"
        AiAction.SUMMARIZE -> "已提炼核心要点"
        AiAction.GENERATE -> "已生成这篇日记"
    }

    private fun failedLabel(kind: AiAction) = when (kind) {
        AiAction.FORMAT -> "AI 排版"
        AiAction.POLISH -> "润色"
        AiAction.SUMMARIZE -> "AI 提炼"
        AiAction.GENERATE -> "生成日记"
    }

    /** The agent's data window: every domain but the notes, read fresh when a tool runs. */
    private val dayTools = AiDayTools(
        container.diary, container.todos, container.habits, container.health, container.food,
        container.repository, container.countdowns, container.goal,
    )

    // ------------------------------------------------------------ extract into notes

    /** A new note from parts of [date]'s text; [onDone] gets its id. */
    fun extractToNew(date: LocalDate, body: String, onDone: (String) -> Unit) = action {
        onDone(container.notes.create(body, SourceRef.day(date)))
    }

    /** Only the result is reported: an append that went into a draft or failed never reads as done. */
    fun extractAppend(date: LocalDate, note: Note, block: String) = action {
        when (val r = container.notes.append(note.id, block, SourceRef.day(date))) {
            AppendResult.Appended -> extracted.emit(Extracted("已追加到《${note.title}》", note.id))
            AppendResult.SavedAsDraft -> extracted.emit(Extracted("保存冲突，内容已存为草稿，可在笔记页处理", null))
            is AppendResult.Failed -> error.value = r.reason
        }
    }

    // ------------------------------------------------------------ weather

    fun retryWeather(place: Place? = null) {
        val id = entry.value?.id ?: return
        fetchWeather(id, place)
    }

    /**
     * Never blocks the body: a separate request, discarded if a newer one started meanwhile. The
     * day comes from the entry, never from the page, which may have moved on while locating.
     */
    private fun fetchWeather(entryId: String, manual: Place?) {
        val settings = container.settings
        if (!settings.weatherAllowed) return
        launchBound {
            var day: LocalDate? = null
            // Only a page still on that day shows the progress; the result lands in its entry anyway.
            fun show(ui: WeatherUi) { if (day == null || _date.value == day) weather.value = ui }
            try {
                val rev = diary.beginWeather(entryId)
                val e = diary.entry(entryId) ?: return@launchBound
                val date = LocalDate.parse(e.date).also { day = it }
                show(WeatherUi.Loading)
                val place = manual
                    ?: e.takeIf { it.lat != null && it.lon != null && it.city != null }?.let { Place(it.lat!!, it.lon!!, it.city) }
                    ?: run {
                        // Ask for the location permission once; after that, fall back quietly.
                        if (!container.weather.hasLocationPermission() && settings.long(KEY_LOCATION_ASKED) == 0L) {
                            settings.putLong(KEY_LOCATION_ASKED, AppClock.millis())
                            askLocation.tryEmit(Unit)
                        }
                        container.weather.locate()
                    }
                if (place == null) {
                    show(WeatherUi.NeedCity)
                    return@launchBound
                }
                val w = container.weather.daily(place, date)
                    ?: WeatherResult(null, null, null, place.city, place.lat, place.lon)
                diary.writeWeather(entryId, rev, w)
                show(if (w.code == null) WeatherUi.Failed else WeatherUi.Idle)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                show(WeatherUi.Failed)
            }
        }
    }

    suspend fun searchCity(q: String): List<Place> = runCatching { container.weather.searchCity(q) }.getOrDefault(emptyList())

    private companion object {
        const val KEY_LOCATION_ASKED = "location_asked_at"
        const val KEY_DATE = "diary_date"
    }

    override fun onCleared() {
        val s = _session.value
        if (s != null) saveScope.launch { s.saveNow(); s.close() }
        super.onCleared()
    }
}
