package com.assetboard.ui.notes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.assetboard.AppContainer
import com.assetboard.data.Note
import com.assetboard.data.NoteSession
import com.assetboard.data.NoteSource
import com.assetboard.data.NoteTopic
import com.assetboard.data.TodoDraft
import com.assetboard.data.ai.AiException
import com.assetboard.domain.AiAction
import com.assetboard.domain.AiEdit
import com.assetboard.domain.DocKind
import com.assetboard.domain.notes.NoteMarkdown
import com.assetboard.domain.notes.NoteMarkdownEdit
import com.assetboard.domain.notes.NoteTags
import com.assetboard.domain.todo.TodoViews
import com.assetboard.ui.ActionViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import java.time.LocalDate

/**
 * One note's page. A new note has no row until its first write; the id it gets then is kept in
 * [handle], so a page brought back after the process was killed opens that note rather than a
 * second empty one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NoteViewModel(private val container: AppContainer, private val handle: SavedStateHandle) : ActionViewModel(container) {
    private val notes = container.notes

    /** Where the page goes once nothing can be lost on the way. */
    sealed interface Leave {
        data object Back : Leave
        data class Diary(val date: LocalDate) : Leave
    }

    private val _noteId = MutableStateFlow(handle.get<String>(KEY_ID) ?: handle.get<String>(ARG_ID)?.takeIf { it.isNotEmpty() })
    val noteId: StateFlow<String?> = _noteId.asStateFlow()
    private val _session = MutableStateFlow<NoteSession?>(null)
    val session: StateFlow<NoteSession?> = _session.asStateFlow()
    /** The page was opened on a note that no longer exists, or that went to the trash. */
    val missing = MutableStateFlow(false)
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** A way out the user took while the text could neither be saved nor drafted: asked before it is dropped. */
    val unsavedLeave = MutableStateFlow<Leave?>(null)

    /** The topic of a note that has no row yet; its first write puts it there. */
    val pendingTopic = MutableStateFlow(
        if (handle.contains(KEY_TOPIC)) handle.get<String>(KEY_TOPIC)?.takeIf { it.isNotEmpty() }
        else handle.get<String>(ARG_TOPIC)?.takeIf { it.isNotEmpty() },
    )

    val note: StateFlow<Note?> = _noteId.flatMapLatest { id -> if (id == null) flowOf(null) else notes.observe(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val sources: StateFlow<List<NoteSource>> = _noteId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else notes.observeSources(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val topics: StateFlow<List<NoteTopic>> = notes.observeTopics().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Existing `#tags` across live notes sorted by frequency for edit-mode autocomplete. */
    val suggestedTags: StateFlow<List<String>> = notes.observeNotes()
        .map { list -> NoteTags.collectCounts(list.map { it.body }).map { it.first } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Saves outlive the screen: the app scope plus the current epoch bound for this screen. */
    private val saveScope: CoroutineScope get() = container.appScope + epoch
    private var statusJob: Job? = null
    private var leaving: Job? = null

    init {
        open()
    }

    private fun open() {
        statusJob?.cancel()
        launchBound {
            val id = _noteId.value
            val n = id?.let { notes.note(it) }
            if (id != null && (n == null || n.deletedAt != null)) {
                _session.value = null
                missing.value = true
                return@launchBound
            }
            val s = NoteSession(notes, saveScope, onCreated = ::created)
            s.topicForNew = pendingTopic.value
            s.open(n)
            _session.value = s
            statusJob = launchBound { watch(s) }
        }
    }

    // Called on the save's thread; the handle and the id flow belong to the main thread.
    private fun created(id: String) {
        viewModelScope.launch(Dispatchers.Main.immediate) {
            handle[KEY_ID] = id
            _noteId.value = id
        }
    }

    /** The session's messages, external DB changes, and status together: all end with the status job. */
    private suspend fun watch(s: NoteSession): Unit = coroutineScope {
        launch { s.messages.collect { messages.emit(it) } }
        launch {
            val observedNote = _noteId.flatMapLatest { id -> if (id == null) flowOf(null) else notes.observe(id) }
            combine(observedNote, _noteId, s.text, s.status) { dbNote, currentId, _, status ->
                Triple(dbNote, currentId, status)
            }.collect { (dbNote, currentId, status) ->
                if (_session.value !== s || status != NoteSession.Status.READY || s.dirty || container.gate.frozen.value) {
                    return@collect
                }
                if (currentId != null && (dbNote == null || dbNote.deletedAt != null)) {
                    s.close()
                    open()
                } else if (currentId != null && dbNote != null &&
                    !s.matchesPersistedBody(dbNote.id, dbNote.bodyRev, dbNote.body)
                ) {
                    s.close()
                    open()
                }
            }
        }
        s.status.collect { st ->
            // The text went into a draft; reload the note from the database.
            if (st == NoteSession.Status.ENDED && _session.value === s) {
                s.close()
                open()
            }
        }
    }

    fun onInput(text: String) {
        _session.value?.onInput(text)
    }

    /** The AI pass running right now, if any: its buttons stay busy meanwhile. */
    val aiBusy = MutableStateFlow<AiAction?>(null)
    val aiPreview = MutableStateFlow("")
    val needAiSetup = MutableSharedFlow<AiAction>(extraBufferCapacity = 1)
    private var aiJob: kotlinx.coroutines.Job? = null

    fun cancelAi() { aiJob?.cancel() }

    /**
     * One AI pass over [text]: [start, end) when a selection is meant, the whole body otherwise.
     * [apply] lands the finished edit on the editor state as one undo step. The body may not
     * change under the wait — typing, undo — and then the result is dropped, not pasted over it.
     */
    fun aiEdit(kind: AiAction, text: String, start: Int, end: Int, apply: (NoteMarkdownEdit.Result) -> Unit) {
        if (aiBusy.value != null) return
        val range = AiEdit.targetRange(text, start, end)
        if (range.isEmpty()) {
            messages.tryEmit("先写点内容再用 AI")
            return
        }
        val session = _session.value ?: return
        aiPreview.value = ""
        aiBusy.value = kind
        aiJob = launchBound {
            try {
                val out = if (kind == AiAction.SUMMARIZE) {
                    val targetText = text.substring(range)
                    val summary = AiEdit.unwrap(
                        container.ai.stream(AiEdit.SUMMARIZE_SYSTEM_NOTE, AiEdit.editUser(targetText)) { partial ->
                            if (_session.value === session && session.text.value == text) {
                                aiPreview.value = AiEdit.stripFrame(AiEdit.unwrap(partial))
                            } else aiPreview.value = ""
                        },
                    ).let(AiEdit::stripFrame).trim()
                    if (!AiEdit.valid(AiAction.SUMMARIZE, targetText, summary) || summary.isBlank()) targetText
                    else spliceSummary(targetText, summary)
                } else {
                    AiEdit.editText({ system, user ->
                        aiPreview.value = ""
                        container.ai.stream(system, user) { partial ->
                            if (_session.value === session && session.text.value == text) {
                                aiPreview.value = AiEdit.stripFrame(AiEdit.unwrap(partial))
                            } else aiPreview.value = ""
                        }
                    }, kind, DocKind.NOTE, text, range)
                }
                if (_session.value !== session || session.text.value != text) {
                    messages.tryEmit("文本已改动，AI 的结果没有应用")
                } else if (out == text.substring(range)) {
                    messages.tryEmit("未应用新的改动，原文已保留")
                } else {
                    apply(AiEdit.replace(text, range.first, range.last + 1, out))
                    messages.tryEmit(when {
                        kind == AiAction.SUMMARIZE -> "已提炼要点与待办，可在工具栏撤销"
                        kind == AiAction.POLISH -> "已润色，可在工具栏撤销"
                        range.first == 0 && range.last == text.lastIndex -> "已排版，大纲已同步更新"
                        else -> "已排版选中内容"
                    })
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: AiException) {
                if (e.missingKey) needAiSetup.tryEmit(kind)
                else messages.tryEmit("${aiActionLabel(kind)}失败：${e.message ?: "未知错误"}")
            } catch (e: Exception) {
                messages.tryEmit("${aiActionLabel(kind)}失败：${e.message ?: "未知错误"}")
            } finally {
                aiPreview.value = ""
                aiBusy.value = null
            }
        }
    }

    private fun aiActionLabel(kind: AiAction): String = when (kind) {
        AiAction.POLISH -> "润色"
        AiAction.SUMMARIZE -> "AI 提炼"
        AiAction.FORMAT -> "AI 排版"
        AiAction.GENERATE -> "AI 生成"
    }

    private fun spliceSummary(targetText: String, summary: String): String {
        val trimmed = targetText.trimStart('\r', '\n')
        if (trimmed.startsWith("# ")) {
            val nl = trimmed.indexOf('\n')
            if (nl > 0) {
                val title = trimmed.substring(0, nl).trimEnd()
                val rest = trimmed.substring(nl + 1).trimStart('\r', '\n')
                return "$title\n\n$summary\n\n$rest"
            }
        }
        return "$summary\n\n$targetText"
    }

    /** Going to the background or putting the keyboard away. */
    fun flush() {
        val s = _session.value ?: return
        saveScope.launch { s.saveNow() }
    }

    /**
     * Goes to [target] through [go] once the text is safe: saved, or in a draft. The session stays
     * on screen until then; text that could not even go into a draft is never dropped without asking.
     */
    fun leave(target: Leave, go: (Leave) -> Unit) {
        val s = _session.value ?: return go(target)
        leaving?.cancel()
        leaving = viewModelScope.launch {
            // On the save scope, so the save lands even if this screen goes away meanwhile.
            val saved = saveScope.async { s.saveBeforeLeaving() }.await()
            when {
                saved -> go(target)
                s.status.value == NoteSession.Status.UNSAVED -> unsavedLeave.value = target
                // A restore holds the gate and collects this text itself; otherwise a save is behind.
                else -> messages.emit(if (container.gate.frozen.value) "正在恢复数据，请稍后再离开" else "刚才的输入还没写完，请停手片刻再离开")
            }
        }
    }

    fun setTopic(topicId: String?) {
        handle[KEY_TOPIC] = topicId.orEmpty()
        val id = _session.value?.noteId ?: note.value?.id
        if (id == null) {
            pendingTopic.value = topicId
            _session.value?.topicForNew = topicId
        } else {
            action { notes.setTopic(id, topicId) }
        }
    }

    fun createTopic(name: String) = action {
        val topicId = notes.createTopic(name)
        setTopic(topicId)
    }

    fun togglePin() {
        val n = note.value ?: return
        action { notes.setPinned(n.id, !n.pinned) }
    }

    /** Copies unchecked checklist items from this note into the default todo inbox via [TodoRepository]. */
    fun exportTasksToTodos(tasks: List<String>, noteTitle: String) = action {
        val clean = tasks.map { NoteMarkdown.stripInline(it).trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return@action
        val existingOpenTitles = container.todos.loadOnce().todos
            .asSequence()
            .filter(TodoViews::isOpen)
            .map { it.title.trim() }
            .toHashSet()
        val origin = noteTitle.trim().takeIf { it.isNotEmpty() }?.let { "来自笔记《$it》" }.orEmpty()
        var created = 0
        var skipped = 0
        for (title in clean) {
            if (!existingOpenTitles.add(title)) {
                skipped++
                continue
            }
            container.todos.create(TodoDraft(title = title, notes = origin))
            created++
        }
        val msg = when {
            created > 0 && skipped == 0 -> "已添加 $created 条到待办"
            created > 0 -> "已添加 $created 条到待办（跳过 $skipped 条重复项）"
            else -> "待办里已有这 $skipped 条未完成事项"
        }
        messages.tryEmit(msg)
    }

    /** Saves first, so what is in the trash is what was on screen. */
    fun delete(onDone: () -> Unit) = action(onDone) {
        val s = _session.value ?: return@action
        s.saveNow()
        val id = s.noteId ?: return@action
        notes.delete(id)
        s.close()
        container.announce("笔记已移到回收站")
    }

    override fun onCleared() {
        val s = _session.value
        if (s != null) saveScope.launch { s.saveNow(); s.close() }
        super.onCleared()
    }

    companion object {
        /** The route's arguments. */
        const val ARG_ID = "id"
        const val ARG_TOPIC = "topic"
        /** The id a new note got on its first write, surviving process death with the page. */
        const val KEY_ID = "noteId"
        /** Selected topic of an unsaved new note, surviving process death. */
        const val KEY_TOPIC = "pendingTopic"
    }
}
