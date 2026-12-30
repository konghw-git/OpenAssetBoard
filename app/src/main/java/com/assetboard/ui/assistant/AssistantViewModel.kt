package com.assetboard.ui.assistant

import android.content.Context
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.assetboard.AppContainer
import com.assetboard.data.BodySave
import com.assetboard.data.ai.ActionApplyResult
import com.assetboard.data.ai.AssistantConversation
import com.assetboard.data.ai.AssistantImageHelper
import com.assetboard.data.ai.AssistantMemoryItem
import com.assetboard.data.ai.AssistantMessage
import com.assetboard.data.ai.AssistantTools
import com.assetboard.data.ai.ChatTurn
import com.assetboard.data.ai.RollbackOutcome
import com.assetboard.data.ai.RollbackPolicy
import com.assetboard.data.ai.UndoCheckpoint
import com.assetboard.data.ai.UndoDomain
import com.assetboard.data.newId
import com.assetboard.domain.AiAgent
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantActionProposal
import com.assetboard.domain.AssistantAgent
import com.assetboard.domain.AssistantAttachment
import com.assetboard.domain.AssistantAutonomyMode
import com.assetboard.domain.AssistantContextPin
import com.assetboard.domain.AssistantHtmlExporter
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.AssistantToolStep
import com.assetboard.domain.AssistantToolset
import com.assetboard.domain.DiaryProposal
import com.assetboard.domain.ThinkingDisplayMode
import com.assetboard.domain.todo.TodoViews
import com.assetboard.ui.ActionViewModel
import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

val ASSISTANT_SCOPES = linkedMapOf("assets" to "资产", "todos" to "待办", "diary" to "日记", "notes" to "笔记")

data class AssistantLiveStats(
    val openTodos: Int = 0,
    val dueTodayTodos: Int = 0,
    val overdueTodos: Int = 0,
    val habitsDone: Int = 0,
    val habitsDue: Int = 0,
    val todayDiaryEmpty: Boolean = true,
    val daysSinceStocktake: Long? = null,
)

sealed interface PendingRollbackAction {
    data class Undo(val checkpointId: String) : PendingRollbackAction
    data class Redo(val checkpointId: String) : PendingRollbackAction
    data class UndoTurn(val turnId: String) : PendingRollbackAction
    data class RollbackToBefore(val checkpointId: String) : PendingRollbackAction
}

@Immutable
data class StreamingOverlay(
    val conversationId: String,
    val messageId: String,
    val text: String = "",
    val reasoning: String = "",
    val steps: List<AssistantToolStep> = emptyList(),
    val progress: String = "正在思考…",
)

data class AssistantState(
    val loaded: Boolean = false,
    val conversations: List<AssistantConversation> = emptyList(),
    val currentId: String? = null,
    val input: String = "",
    val busy: Boolean = false,
    val progress: String = "",
    val applying: Set<String> = emptySet(),
    val storageError: String? = null,
    val autonomyMode: AssistantAutonomyMode = AssistantAutonomyMode.SMART,
    val thinkingDisplayMode: ThinkingDisplayMode = ThinkingDisplayMode.FULL,
    val webEnabled: Boolean = false,
    val attachments: List<AssistantAttachment> = emptyList(),
    val contextPins: List<AssistantContextPin> = emptyList(),
    val pinCandidates: List<AssistantContextPin> = emptyList(),
    val checkpoints: List<UndoCheckpoint> = emptyList(),
    val memories: List<AssistantMemoryItem> = emptyList(),
    val staleConflict: RollbackOutcome.StaleConflict? = null,
    val pendingConflictAction: PendingRollbackAction? = null,
    val liveStats: AssistantLiveStats = AssistantLiveStats(),
    val diaryEdits: Map<String, String> = emptyMap(),
) {
    val current get() = conversations.firstOrNull { it.id == currentId }
    val activeCheckpointCount get() = checkpoints.count { !it.reverted }
}

class AssistantViewModel(private val container: AppContainer) : ActionViewModel(container) {
    val state = MutableStateFlow(
        AssistantState(
            autonomyMode = AssistantAutonomyMode.fromKey(container.settings.assistantAutonomyMode.value),
            thinkingDisplayMode = ThinkingDisplayMode.fromKey(container.settings.assistantThinkingDisplay.value),
            webEnabled = container.settings.assistantWebEnabled.value,
        ),
    )
    /**
     * Dedicated high-frequency streaming overlay isolated from [state] so token & reasoning deltas
     * only recompose the single active streaming message instead of the entire AI screen.
     */
    val streaming = MutableStateFlow<StreamingOverlay?>(null)
    val notices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    private var request: Job? = null
    private val proposalOwners = mutableMapOf<String, AssistantTools>()
    private val actionOwners = mutableMapOf<String, AssistantTools>()
    private val persistence = Mutex()
    private var loadFailed = false

    init {
        viewModelScope.launch {
            val cps = runCatching { container.assistantUndo.load() }.getOrDefault(emptyList())
            val mems = runCatching { container.assistantMemory.load() }.getOrDefault(emptyList())
            val stats = runCatching { computeLiveStats() }.getOrDefault(AssistantLiveStats())
            try {
                val all = container.assistantHistory.load()
                val initialId = all.firstOrNull { !it.isArchived }?.id
                state.value = state.value.copy(
                    loaded = true,
                    conversations = all,
                    currentId = initialId,
                    checkpoints = cps,
                    memories = mems,
                    liveStats = stats,
                )
            } catch (e: Exception) {
                loadFailed = true
                state.value = state.value.copy(
                    loaded = true,
                    storageError = e.message ?: "无法读取对话记录",
                    checkpoints = cps,
                    memories = mems,
                    liveStats = stats,
                )
            }
            if (state.value.current == null) newConversation()
        }
    }

    fun refreshAuxiliaryData() {
        viewModelScope.launch {
            val cps = runCatching { container.assistantUndo.load() }.getOrDefault(emptyList())
            val mems = runCatching { container.assistantMemory.load() }.getOrDefault(emptyList())
            val stats = runCatching { computeLiveStats() }.getOrDefault(AssistantLiveStats())
            state.value = state.value.copy(checkpoints = cps, memories = mems, liveStats = stats)
        }
    }

    private suspend fun computeLiveStats(): AssistantLiveStats = withContext(Dispatchers.IO) {
        val today = AppClock.today()
        val td = runCatching { container.todos.loadOnce() }.getOrNull()
        val open = td?.todos?.filter { it.deletedAt == null && TodoViews.isOpen(it) }.orEmpty()
        val dueToday = open.count { TodoViews.inToday(it, today) }
        val overdue = open.count { TodoViews.isOverdue(it, today) }
        val habitDay = runCatching { container.habits.observeDay(today).first() }.getOrNull()
        val diaryEmpty = runCatching { container.diary.entryOn(today)?.body.isNullOrBlank() }.getOrDefault(true)
        val daysSinceStocktake = runCatching {
            val ld = container.repository.loadOnce()
            val last = ld.snapshots.maxOfOrNull { it.at } ?: return@runCatching null
            ChronoUnit.DAYS.between(Instant.ofEpochMilli(last).atZone(AppClock.clock.zone).toLocalDate(), today).coerceAtLeast(0)
        }.getOrNull()
        AssistantLiveStats(
            openTodos = open.size,
            dueTodayTodos = dueToday,
            overdueTodos = overdue,
            habitsDone = habitDay?.done ?: 0,
            habitsDue = habitDay?.due ?: 0,
            todayDiaryEmpty = diaryEmpty,
            daysSinceStocktake = daysSinceStocktake,
        )
    }

    fun loadPinCandidates() {
        viewModelScope.launch(Dispatchers.IO) {
            val scopes = state.value.current?.scopes ?: ASSISTANT_SCOPES.keys
            val hidden = container.settings.hideAmounts.value
            val today = AppClock.today()
            val list = mutableListOf<AssistantContextPin>()
            if ("diary" in scopes) {
                list += AssistantContextPin("diary", today.toString(), "今日日记 ($today)")
                runCatching {
                    container.diary.observeBetween(today.minusDays(120), today.minusDays(1)).first()
                        .filter { it.deletedAt == null && it.body.isNotBlank() }
                        .sortedByDescending { it.date }
                        .take(20)
                        .forEach { entry ->
                            val firstLine = entry.body.trim().lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().take(12)
                            val label = if (firstLine.isNotEmpty()) "${entry.date} 日记 · $firstLine" else "${entry.date} 日记"
                            list += AssistantContextPin("diary", entry.date, label)
                        }
                }
            }
            if ("assets" in scopes && !hidden) {
                runCatching {
                    container.repository.loadOnce().accounts.filterNot { it.isDisabled }
                        .sortedWith(compareBy({ it.sortOrder }, { it.id }))
                        .take(30)
                        .forEach {
                            list += AssistantContextPin("account", it.id, it.name)
                        }
                }
            }
            if ("todos" in scopes) {
                runCatching {
                    container.todos.loadOnce().todos
                        .filter { it.deletedAt == null && TodoViews.isOpen(it) }
                        .sortedWith(
                            compareBy<com.assetboard.data.Todo>(
                                { !it.important },
                                { !TodoViews.isOverdue(it, today) && !TodoViews.inToday(it, today) },
                                { it.deadline ?: "9999" },
                                { it.planDate ?: "9999" },
                                { it.sortOrder },
                            ),
                        )
                        .take(40)
                        .forEach {
                            list += AssistantContextPin("todo", it.id, it.title)
                        }
                }
            }
            if ("notes" in scopes) {
                runCatching {
                    container.notes.observeNotes().first()
                        .filter { it.deletedAt == null }
                        .sortedWith(compareByDescending<com.assetboard.data.Note> { it.pinned }.thenByDescending { it.updatedAt })
                        .take(40)
                        .forEach {
                            list += AssistantContextPin("note", it.id, it.title)
                        }
                }
            }
            state.value = state.value.copy(pinCandidates = list)
        }
    }

    fun updateDiaryDraft(proposalId: String, originalAfter: String, editedAfter: String) {
        val next = if (editedAfter == originalAfter) {
            state.value.diaryEdits - proposalId
        } else {
            state.value.diaryEdits + (proposalId to editedAfter)
        }
        state.value = state.value.copy(diaryEdits = next)
    }

    fun input(text: String) { state.value = state.value.copy(input = text.take(8_000)) }

    fun setAutonomyMode(mode: AssistantAutonomyMode) {
        container.settings.setAssistantAutonomyMode(mode.key)
        state.value = state.value.copy(autonomyMode = mode)
        notices.tryEmit(
            when (mode) {
                AssistantAutonomyMode.READ_ONLY -> "已切换为「只读咨询」：仅查阅与分析，不修改数据"
                AssistantAutonomyMode.SMART -> "已切换为「智能执行」：轻量写直接落库并可一键撤回，改删需确认"
                AssistantAutonomyMode.CONFIRM_ALL -> "已切换为「步步确认」：所有写操作均先预览确认"
            },
        )
    }

    fun setWebEnabled(enabled: Boolean) {
        container.settings.setBool(container.settings.assistantWebEnabled, enabled)
        state.value = state.value.copy(webEnabled = enabled)
        notices.tryEmit(if (enabled) "已开启「联网参考」：AI 可只读抓取你指定的公开网址" else "已关闭「联网参考」")
    }

    fun setThinkingDisplayMode(mode: ThinkingDisplayMode) {
        container.settings.setAssistantThinkingDisplay(mode.key)
        state.value = state.value.copy(thinkingDisplayMode = mode)
        notices.tryEmit(
            when (mode) {
                ThinkingDisplayMode.FULL -> "思考显示：完整展开过程与步骤"
                ThinkingDisplayMode.COMPACT -> "思考显示：精简摘要模式（默认折叠）"
                ThinkingDisplayMode.OFF -> "思考显示：已关闭思考过程展示"
            },
        )
    }

    fun exportConversationHtmlById(context: Context, uri: Uri, conversationId: String, model: String) {
        viewModelScope.launch {
            val conversation = state.value.conversations.firstOrNull { it.id == conversationId }
                ?: withContext(Dispatchers.IO) {
                    runCatching { container.assistantHistory.load().firstOrNull { it.id == conversationId } }.getOrNull()
                }
            if (conversation == null) {
                notices.emit("未找到要导出的对话")
                return@launch
            }
            exportConversationHtml(context, uri, conversation, model)
        }
    }

    fun exportConversationHtml(context: Context, uri: Uri, conversation: AssistantConversation, model: String) {
        if (container.settings.hideAmounts.value && "assets" in conversation.scopes) {
            notices.tryEmit("含资产资料的对话已隐藏，请先显示金额后再导出")
            return
        }
        viewModelScope.launch {
            try {
                val html = withContext(Dispatchers.Default) {
                    AssistantHtmlExporter.export(conversation, model = model)
                }
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(uri, "wt")
                        ?: throw java.io.IOException("无法写入所选文件位置")
                    out.use { it.write(html.toByteArray(Charsets.UTF_8)) }
                }
                notices.emit("已导出完整对话（HTML 格式）")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notices.emit("导出失败：${e.message ?: "请检查存储权限后重试"}")
            }
        }
    }

    fun shareConversationHtml(context: Context, conversation: AssistantConversation, model: String) {
        if (container.settings.hideAmounts.value && "assets" in conversation.scopes) {
            notices.tryEmit("含资产资料的对话已隐藏，请先显示金额后再分享")
            return
        }
        viewModelScope.launch {
            try {
                val fileName = AssistantHtmlExporter.suggestedFileName(conversation)
                val html = withContext(Dispatchers.Default) {
                    AssistantHtmlExporter.export(conversation, model = model)
                }
                val file = withContext(Dispatchers.IO) {
                    val dir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
                    dir.listFiles()?.forEach { old -> runCatching { old.delete() } }
                    java.io.File(dir, fileName).apply { writeText(html, Charsets.UTF_8) }
                }
                val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
                val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/html")
                    .putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    .putExtra(android.content.Intent.EXTRA_SUBJECT, conversation.title.ifBlank { "日盈 AI 对话导出" })
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val chooser = android.content.Intent.createChooser(send, "分享完整对话（HTML）")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notices.emit("分享失败：${e.message ?: "请重试"}")
            }
        }
    }

    fun addContextPin(pin: AssistantContextPin) {
        if (state.value.contextPins.any { it.kind == pin.kind && it.id == pin.id }) return
        state.value = state.value.copy(contextPins = (state.value.contextPins + pin).take(6))
    }

    fun removeContextPin(kind: String, id: String) {
        state.value = state.value.copy(contextPins = state.value.contextPins.filterNot { it.kind == kind && it.id == id })
    }

    fun addImageAttachment(context: Context, uri: Uri, label: String = "图片") {
        if (state.value.attachments.size >= 3) {
            notices.tryEmit("单条消息最多附加 3 张图片")
            return
        }
        viewModelScope.launch {
            try {
                val att = AssistantImageHelper.loadAttachment(context, uri, label)
                state.value = state.value.copy(attachments = state.value.attachments + att)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notices.tryEmit(e.message ?: "读取图片失败")
            }
        }
    }

    fun removeAttachment(id: String) {
        state.value = state.value.copy(attachments = state.value.attachments.filterNot { it.id == id })
    }

    fun newConversation(scopes: Set<String> = state.value.current?.scopes ?: ASSISTANT_SCOPES.keys) {
        if (!state.value.loaded || state.value.busy || state.value.applying.isNotEmpty()) return
        val now = AppClock.millis()
        val conversation = AssistantConversation(newId(), "新对话", scopes = scopes.toSet(), createdAt = now, updatedAt = now)
        val active = (listOf(conversation) + state.value.conversations.filter { !it.isArchived }).take(20)
        val archived = state.value.conversations.filter { it.isArchived }.take(30)
        state.value = state.value.copy(
            conversations = active + archived,
            currentId = conversation.id,
            input = "",
            attachments = emptyList(),
            contextPins = emptyList(),
        )
        persist()
    }

    fun select(id: String) {
        if (state.value.loaded && !state.value.busy && state.value.applying.isEmpty() && state.value.conversations.any { it.id == id }) {
            state.value = state.value.copy(currentId = id, input = "", attachments = emptyList(), contextPins = emptyList())
        }
    }

    fun renameConversation(id: String, title: String) {
        val clean = title.trim().take(48)
        if (!state.value.loaded || clean.isEmpty()) return
        state.value = state.value.copy(conversations = state.value.conversations.map {
            if (it.id == id) it.copy(title = clean) else it
        })
        persist()
    }

    fun archiveConversation(id: String) {
        if (!state.value.loaded || state.value.busy || state.value.applying.isNotEmpty()) return
        val target = state.value.conversations.firstOrNull { it.id == id } ?: return
        if (target.isArchived) return
        val now = AppClock.millis()
        val updated = state.value.conversations.map {
            if (it.id == id) it.copy(archivedAt = now) else it
        }
        val nextCurrentId = if (state.value.currentId == id) {
            updated.firstOrNull { !it.isArchived }?.id
        } else {
            state.value.currentId
        }
        state.value = state.value.copy(
            conversations = updated,
            currentId = nextCurrentId,
            input = if (state.value.currentId == id) "" else state.value.input,
            attachments = if (state.value.currentId == id) emptyList() else state.value.attachments,
            contextPins = if (state.value.currentId == id) emptyList() else state.value.contextPins,
        )
        if (state.value.current == null) newConversation(target.scopes) else persist()
        notices.tryEmit("已归档对话，可在「对话历史 → 已归档」中恢复或删除")
    }

    fun unarchiveConversation(id: String) {
        if (!state.value.loaded || state.value.busy || state.value.applying.isNotEmpty()) return
        val target = state.value.conversations.firstOrNull { it.id == id } ?: return
        if (!target.isArchived) return
        val now = AppClock.millis()
        val updated = state.value.conversations.map {
            if (it.id == id) it.copy(archivedAt = null, updatedAt = now) else it
        }
        state.value = state.value.copy(conversations = updated)
        persist()
        notices.tryEmit("已恢复到活跃对话")
    }

    fun deleteConversation(id: String) {
        if (!state.value.loaded || state.value.busy || state.value.applying.isNotEmpty()) return
        val target = state.value.conversations.firstOrNull { it.id == id }
        val remaining = state.value.conversations.filterNot { it.id == id }
        val nextCurrentId = if (state.value.currentId == id) {
            remaining.firstOrNull { !it.isArchived }?.id
        } else {
            state.value.currentId
        }
        state.value = state.value.copy(
            conversations = remaining,
            currentId = nextCurrentId,
        )
        if (state.value.current == null) newConversation(target?.scopes ?: ASSISTANT_SCOPES.keys) else persist()
        notices.tryEmit("已删除对话")
    }

    fun scopes(scopes: Set<String>) {
        if (!state.value.loaded || state.value.busy || state.value.applying.isNotEmpty()) return
        val current = state.value.current ?: return
        val next = scopes.toSet()
        if (next == current.scopes) return
        val narrowed = current.scopes.any { it !in next }
        if (current.messages.isNotEmpty() && narrowed) {
            newConversation(next)
        } else {
            updateCurrent { it.copy(scopes = next) }
            persist()
            if (current.messages.isNotEmpty()) notices.tryEmit("已开启新的资料范围")
        }
    }

    fun sendWithoutAssets(text: String) {
        val current = state.value.current ?: return
        if (current.messages.isEmpty() && "assets" in current.scopes) {
            scopes(current.scopes - "assets")
        }
        send(text)
    }

    fun send(text: String = state.value.input) {
        val attached = state.value.attachments
        val pins = state.value.contextPins
        val rawQuestion = text.trim().take(8_000)
        val question = rawQuestion.ifBlank { if (attached.isNotEmpty()) "请识别这张图片中的信息，并帮我完成对应记录或整理。" else "" }
        if (!state.value.loaded || state.value.busy || state.value.applying.isNotEmpty() || question.isBlank()) return
        val conversation = state.value.current ?: return
        val answerId = newId()
        val turnId = newId()
        val sentAt = AppClock.millis()
        val displayQuestion = if (pins.isEmpty()) question else {
            pins.joinToString(" ") { "@${it.title}" } + "\n" + question
        }
        updateCurrent {
            it.copy(
                title = if (it.messages.isEmpty()) question.take(32) else it.title,
                archivedAt = null,
                messages = (it.messages +
                    AssistantMessage(newId(), "user", displayQuestion, attachmentLabels = attached.map { a -> a.label }, createdAt = sentAt) +
                    AssistantMessage(answerId, "assistant", "", status = "streaming", turnId = turnId, createdAt = sentAt)).takeLast(60),
            )
        }
        state.value = state.value.copy(
            input = "",
            attachments = emptyList(),
            contextPins = emptyList(),
            busy = true,
            progress = "正在思考…",
        )
        streaming.value = StreamingOverlay(
            conversationId = conversation.id,
            messageId = answerId,
            progress = "正在思考…",
        )
        persist()
        val mode = state.value.autonomyMode
        val webOn = state.value.webEnabled
        val priorToolsets = inferPriorToolsets(conversation)
        val tools = AssistantTools.forSuperAgent(
            container = container,
            scopes = conversation.scopes,
            autonomyMode = mode,
            webEnabled = webOn,
            turnId = turnId,
            conversationId = conversation.id,
            messageId = answerId,
            initialPrompt = displayQuestion,
            contextPins = pins,
            priorToolsets = priorToolsets,
        )
        val gateway = container.ai.assistantSession { tools.tools() }
        request = launchBound {
            var latestText = ""
            var latestReasoning = ""
            var lastReceiptCount = 0
            var lastCardCount = 0
            val liveSteps = linkedMapOf<String, AssistantToolStep>()
            try {
                val history = (conversation.messages.filter { it.status == "complete" }.map(::modelTurn) +
                    AiAgent.Turn("user", displayQuestion, attachments = attached)).takeLast(20)
                val memorySummary = runCatching { container.assistantMemory.formatForPrompt() }.getOrDefault("")
                val liveContext = runCatching { tools.buildDynamicContext(container.settings.hideAmounts.value) }.getOrDefault("")
                var previewAt = 0L
                var reasoningAt = 0L
                var savedPreviewAt = 0L
                val reply = AssistantAgent.runWithTrace(
                    history = history,
                    tools = tools.tools(),
                    toolsProvider = { tools.tools() },
                    chat = { turns, streamText, streamReasoning ->
                        val activeTools = tools.tools()
                        val system = AssistantAgent.agentSystemPrompt(
                            tools = activeTools,
                            today = AppClock.today(),
                            autonomyMode = mode,
                            memorySummary = memorySummary,
                            liveContext = liveContext,
                            webEnabled = webOn && container.settings.networkEnabled.value,
                            availableToolsets = tools.unloadedToolsets(),
                        )
                        gateway.streamChat(
                            system,
                            turns.map { ChatTurn(it.role, it.content, it.reasoning, it.attachments) },
                            streamText,
                            streamReasoning,
                        )
                    },
                    onText = { partial ->
                        withContext(Dispatchers.Main.immediate) {
                            if (partial == latestText) return@withContext
                            latestText = partial
                            val now = System.nanoTime()
                            if (partial.isEmpty() || previewAt == 0L || now - previewAt >= 80_000_000L) {
                                val cur = streaming.value
                                if (cur != null && cur.messageId == answerId && cur.text != partial) {
                                    streaming.value = cur.copy(text = partial)
                                }
                                previewAt = if (partial.isEmpty()) 0L else now
                            }
                            if (partial.isNotEmpty() && (savedPreviewAt == 0L || now - savedPreviewAt >= 3_000_000_000L)) {
                                persistStreamingSnapshot(conversation.id, answerId, latestText, latestReasoning, liveSteps.values.toList())
                                savedPreviewAt = now
                            }
                        }
                    },
                    onReasoning = { thought ->
                        withContext(Dispatchers.Main.immediate) {
                            if (thought == latestReasoning) return@withContext
                            latestReasoning = thought
                            val now = System.nanoTime()
                            if (reasoningAt == 0L || now - reasoningAt >= 120_000_000L) {
                                val cur = streaming.value
                                if (cur != null && cur.messageId == answerId) {
                                    streaming.value = cur.copy(reasoning = thought, progress = "深度思考中…")
                                }
                                reasoningAt = now
                            }
                        }
                    },
                    onTool = { name ->
                        withContext(Dispatchers.Main.immediate) {
                            val label = toolLabel(name)
                            val cur = streaming.value
                            if (cur != null && cur.messageId == answerId && cur.progress != label) {
                                streaming.value = cur.copy(progress = label)
                            }
                        }
                    },
                    onStep = { step ->
                        withContext(Dispatchers.Main.immediate) {
                            liveSteps[step.id] = step
                            val stepsList = liveSteps.values.toList()
                            val cur = streaming.value
                            if (cur != null && cur.messageId == answerId) {
                                streaming.value = cur.copy(steps = stepsList)
                            }
                            val nextReceipts = tools.receipts
                            val nextCards = tools.cards
                            if (nextReceipts.size != lastReceiptCount || nextCards.size != lastCardCount) {
                                lastReceiptCount = nextReceipts.size
                                lastCardCount = nextCards.size
                                updateMessage(conversation.id, answerId) {
                                    it.copy(receipts = nextReceipts, cards = nextCards)
                                }
                            }
                        }
                    },
                )
                tools.proposals.forEach { proposalOwners[it.id] = tools }
                tools.actions.forEach { actionOwners[it.id] = tools }
                val pendingStates = buildMap {
                    tools.proposals.forEach { put(it.id, "pending") }
                    tools.actions.forEach { put(it.id, "pending") }
                }
                updateMessage(conversation.id, answerId) {
                    it.copy(
                        text = reply,
                        reasoning = latestReasoning.ifBlank { it.reasoning },
                        steps = liveSteps.values.toList(),
                        sources = tools.sources,
                        proposals = tools.proposals,
                        actions = tools.actions,
                        receipts = tools.receipts,
                        cards = tools.cards,
                        status = "complete",
                        actionStates = pendingStates,
                    )
                }
                gateway.lastTokenUsage()?.let { usage ->
                    if (usage.promptTokens > 0) {
                        val now = AppClock.millis()
                        state.value = state.value.copy(
                            conversations = state.value.conversations.map { conv ->
                                if (conv.id != conversation.id) conv else conv.copy(
                                    updatedAt = now,
                                    lastPromptTokens = usage.promptTokens,
                                    lastCompletionTokens = usage.completionTokens,
                                    lastUsageMessageCount = conv.messages.count { m -> m.status == "complete" },
                                )
                            },
                        )
                    }
                }
            } catch (e: CancellationException) {
                val finalSteps = liveSteps.values.map { s -> if (s.status == "running") s.copy(status = "error") else s }
                updateMessage(conversation.id, answerId) { msg ->
                    msg.copy(
                        text = latestText.ifBlank { msg.text },
                        reasoning = latestReasoning.ifBlank { msg.reasoning },
                        receipts = tools.receipts,
                        cards = tools.cards,
                        status = "interrupted",
                        steps = finalSteps,
                    )
                }
                throw e
            } catch (e: Exception) {
                val finalSteps = liveSteps.values.map { s -> if (s.status == "running") s.copy(status = "error") else s }
                updateMessage(conversation.id, answerId) { msg ->
                    val baseText = latestText.ifBlank { msg.text }
                    msg.copy(
                        text = if (baseText.isBlank()) e.message ?: "请求失败，请重试" else baseText + "\n\n" + (e.message ?: "生成中断"),
                        reasoning = latestReasoning.ifBlank { msg.reasoning },
                        receipts = tools.receipts,
                        cards = tools.cards,
                        status = "error",
                        steps = finalSteps,
                    )
                }
            } finally {
                withContext(NonCancellable) {
                    streaming.value = null
                    state.value = state.value.copy(busy = false, progress = "")
                    persistSuspend()
                    refreshAuxiliaryData()
                }
            }
        }
    }

    fun cancel() { request?.cancel() }

    /** Retry an interrupted/failed answer or regenerate the latest completed answer (unless it already applied writes). */
    fun retry() {
        val c = state.value.current ?: return
        val last = c.messages.lastOrNull() ?: return
        if (state.value.busy || state.value.applying.isNotEmpty() || last.role != "assistant") return
        if (last.actionStates.values.any { it == "applied" } || last.receipts.any { !it.reverted }) return
        val question = c.messages.getOrNull(c.messages.lastIndex - 1)?.takeIf { it.role == "user" }?.text ?: return
        updateCurrent { it.copy(messages = it.messages.dropLast(2)) }
        send(question)
    }

    fun reject(messageId: String, proposal: DiaryProposal) {
        val id = state.value.currentId ?: return
        if (proposal.id in state.value.applying) return
        proposalOwners.remove(proposal.id)
        state.value = state.value.copy(diaryEdits = state.value.diaryEdits - proposal.id)
        updateMessage(id, messageId) { it.copy(actionStates = it.actionStates + (proposal.id to "rejected")) }
        persist()
    }

    fun apply(messageId: String, proposal: DiaryProposal, editedAfter: String? = null) {
        val id = state.value.currentId ?: return
        val message = state.value.current?.messages?.find { it.id == messageId } ?: return
        if (state.value.busy || proposal.id in state.value.applying || message.actionStates[proposal.id] != "pending") return
        val owner = proposalOwners[proposal.id] ?: return
        val effectiveEdit = editedAfter ?: state.value.diaryEdits[proposal.id]
        state.value = state.value.copy(applying = state.value.applying + proposal.id)
        launchBound {
            try {
                val outcome = owner.applyWithReceipt(proposal, effectiveEdit)
                when (val saved = outcome.save) {
                    is BodySave.Saved -> {
                        val finalBody = (effectiveEdit ?: proposal.after).trimEnd()
                        updateMessage(id, messageId) { msg ->
                            msg.copy(
                                proposals = msg.proposals.map { p -> if (p.id == proposal.id) p.copy(after = finalBody) else p },
                                actionStates = msg.actionStates + (proposal.id to "applied"),
                                receipts = if (outcome.receipt != null) msg.receipts + outcome.receipt else msg.receipts,
                            )
                        }
                        proposalOwners.remove(proposal.id)
                        state.value = state.value.copy(diaryEdits = state.value.diaryEdits - proposal.id)
                        notices.emit(if (proposal.before.isEmpty()) "日记已保存（可随时撤回）" else "日记已更新，原文已保留且可随时撤回")
                    }
                    is BodySave.Conflict -> {
                        state.value = state.value.copy(diaryEdits = state.value.diaryEdits - proposal.id)
                        updateMessage(id, messageId) { it.copy(actionStates = it.actionStates + (proposal.id to "expired")) }
                        notices.emit(saved.reason + "，请重新生成修改建议")
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notices.emit(e.message ?: "保存失败，请重试") }
            finally {
                state.value = state.value.copy(applying = state.value.applying - proposal.id)
                persist()
                refreshAuxiliaryData()
            }
        }
    }

    fun rejectAction(messageId: String, action: AssistantActionProposal) {
        val id = state.value.currentId ?: return
        if (action.id in state.value.applying) return
        actionOwners.remove(action.id)
        updateMessage(id, messageId) { it.copy(actionStates = it.actionStates + (action.id to "rejected")) }
        persist()
    }

    fun applyAction(messageId: String, action: AssistantActionProposal) {
        val id = state.value.currentId ?: return
        val message = state.value.current?.messages?.find { it.id == messageId } ?: return
        if (state.value.busy || action.id in state.value.applying || message.actionStates[action.id] != "pending") return
        val owner = actionOwners[action.id] ?: return
        state.value = state.value.copy(applying = state.value.applying + action.id)
        launchBound {
            try {
                when (val outcome = owner.applyAction(action)) {
                    is ActionApplyResult.Applied -> {
                        updateMessage(id, messageId) { msg ->
                            val nextSources = if (outcome.source != null && msg.sources.none { it.kind == outcome.source.kind && it.id == outcome.source.id }) {
                                msg.sources + outcome.source
                            } else msg.sources
                            msg.copy(
                                sources = nextSources,
                                receipts = if (outcome.receipt != null) msg.receipts + outcome.receipt else msg.receipts,
                                actionStates = msg.actionStates + (action.id to "applied"),
                            )
                        }
                        actionOwners.remove(action.id)
                        notices.emit(outcome.summary)
                    }
                    is ActionApplyResult.Conflict -> {
                        updateMessage(id, messageId) { it.copy(actionStates = it.actionStates + (action.id to "expired")) }
                        notices.emit(outcome.reason + "，请重新生成操作建议")
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notices.emit(e.message ?: "执行失败，请重试") }
            finally {
                state.value = state.value.copy(applying = state.value.applying - action.id)
                persist()
                refreshAuxiliaryData()
            }
        }
    }

    /** Batch-confirm multiple pending proposals (diaries and/or actions) in one click. */
    fun applySelectedActions(messageId: String, selected: List<AssistantActionProposal>) =
        applyBatch(messageId, emptyList(), selected)

    /** Batch-confirm selected diary proposals and/or structured write actions in a single message. */
    fun applyBatch(
        messageId: String,
        diaries: List<DiaryProposal>,
        actions: List<AssistantActionProposal>,
    ) {
        if ((diaries.isEmpty() && actions.isEmpty()) || state.value.busy) return
        val id = state.value.currentId ?: return
        val message = state.value.current?.messages?.find { it.id == messageId } ?: return
        val runnableDiaries = diaries.filter {
            it.id !in state.value.applying && message.actionStates[it.id] == "pending" && it.id in proposalOwners
        }
        val runnableActions = actions.filter {
            it.id !in state.value.applying && message.actionStates[it.id] == "pending" && it.id in actionOwners
        }
        val runningIds = (runnableDiaries.map { it.id } + runnableActions.map { it.id }).toSet()
        if (runningIds.isEmpty()) return
        state.value = state.value.copy(applying = state.value.applying + runningIds)
        launchBound {
            var appliedCount = 0
            var conflictCount = 0
            try {
                for (proposal in runnableDiaries) {
                    val owner = proposalOwners[proposal.id] ?: continue
                    val edited = state.value.diaryEdits[proposal.id]
                    val outcome = owner.applyWithReceipt(proposal, edited)
                    when (outcome.save) {
                        is BodySave.Saved -> {
                            appliedCount++
                            val finalBody = (edited ?: proposal.after).trimEnd()
                            updateMessage(id, messageId) { msg ->
                                msg.copy(
                                    proposals = msg.proposals.map { p -> if (p.id == proposal.id) p.copy(after = finalBody) else p },
                                    actionStates = msg.actionStates + (proposal.id to "applied"),
                                    receipts = if (outcome.receipt != null) msg.receipts + outcome.receipt else msg.receipts,
                                )
                            }
                            proposalOwners.remove(proposal.id)
                            state.value = state.value.copy(diaryEdits = state.value.diaryEdits - proposal.id)
                        }
                        is BodySave.Conflict -> {
                            conflictCount++
                            state.value = state.value.copy(diaryEdits = state.value.diaryEdits - proposal.id)
                            updateMessage(id, messageId) { it.copy(actionStates = it.actionStates + (proposal.id to "expired")) }
                        }
                    }
                }
                for (action in runnableActions) {
                    val owner = actionOwners[action.id] ?: continue
                    when (val outcome = owner.applyAction(action)) {
                        is ActionApplyResult.Applied -> {
                            appliedCount++
                            updateMessage(id, messageId) { msg ->
                                val nextSources = if (outcome.source != null && msg.sources.none { it.kind == outcome.source.kind && it.id == outcome.source.id }) {
                                    msg.sources + outcome.source
                                } else msg.sources
                                msg.copy(
                                    sources = nextSources,
                                    receipts = if (outcome.receipt != null) msg.receipts + outcome.receipt else msg.receipts,
                                    actionStates = msg.actionStates + (action.id to "applied"),
                                )
                            }
                            actionOwners.remove(action.id)
                        }
                        is ActionApplyResult.Conflict -> {
                            conflictCount++
                            updateMessage(id, messageId) { it.copy(actionStates = it.actionStates + (action.id to "expired")) }
                        }
                    }
                }
                when {
                    appliedCount > 0 && conflictCount > 0 ->
                        notices.emit("已一键确认 $appliedCount 项修改（$conflictCount 项因原文变化已跳过，均支持单条或整批撤回）")
                    appliedCount > 0 ->
                        notices.emit("已一键确认 $appliedCount 项修改（改得不对可随时单条或整批撤回）")
                    conflictCount > 0 ->
                        notices.emit("所选修改因记录已变化未能应用，请重新生成建议")
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notices.emit(e.message ?: "批量执行出错") }
            finally {
                state.value = state.value.copy(applying = state.value.applying - runningIds)
                persist()
                refreshAuxiliaryData()
            }
        }
    }

    /** Dismiss multiple pending diaries and/or actions in a single message at once. */
    fun rejectBatch(
        messageId: String,
        diaries: List<DiaryProposal>,
        actions: List<AssistantActionProposal>,
    ) {
        val id = state.value.currentId ?: return
        val ids = (diaries.map { it.id } + actions.map { it.id }).filter { it !in state.value.applying }
        if (ids.isEmpty()) return
        ids.forEach {
            proposalOwners.remove(it)
            actionOwners.remove(it)
        }
        state.value = state.value.copy(diaryEdits = state.value.diaryEdits - ids.toSet())
        updateMessage(id, messageId) { msg ->
            msg.copy(actionStates = msg.actionStates + ids.associateWith { "rejected" })
        }
        persist()
    }

    /** One-click confirm every pending diary and write action across the current conversation. */
    fun applyAllPending() {
        if (state.value.busy) return
        val conv = state.value.current ?: return
        val diaryJobs = mutableListOf<Pair<String, DiaryProposal>>()
        val actionJobs = mutableListOf<Pair<String, AssistantActionProposal>>()
        for (msg in conv.messages) {
            msg.proposals.filter {
                it.id !in state.value.applying && msg.actionStates[it.id] == "pending" && it.id in proposalOwners
            }.forEach { diaryJobs += msg.id to it }
            msg.actions.filter {
                it.id !in state.value.applying && msg.actionStates[it.id] == "pending" && it.id in actionOwners
            }.forEach { actionJobs += msg.id to it }
        }
        val runningIds = (diaryJobs.map { it.second.id } + actionJobs.map { it.second.id }).toSet()
        if (runningIds.isEmpty()) return
        val convId = conv.id
        state.value = state.value.copy(applying = state.value.applying + runningIds)
        launchBound {
            var appliedCount = 0
            var conflictCount = 0
            try {
                for ((msgId, proposal) in diaryJobs) {
                    val owner = proposalOwners[proposal.id] ?: continue
                    val edited = state.value.diaryEdits[proposal.id]
                    val outcome = owner.applyWithReceipt(proposal, edited)
                    when (outcome.save) {
                        is BodySave.Saved -> {
                            appliedCount++
                            val finalBody = (edited ?: proposal.after).trimEnd()
                            updateMessage(convId, msgId) { msg ->
                                msg.copy(
                                    proposals = msg.proposals.map { p -> if (p.id == proposal.id) p.copy(after = finalBody) else p },
                                    actionStates = msg.actionStates + (proposal.id to "applied"),
                                    receipts = if (outcome.receipt != null) msg.receipts + outcome.receipt else msg.receipts,
                                )
                            }
                            proposalOwners.remove(proposal.id)
                            state.value = state.value.copy(diaryEdits = state.value.diaryEdits - proposal.id)
                        }
                        is BodySave.Conflict -> {
                            conflictCount++
                            state.value = state.value.copy(diaryEdits = state.value.diaryEdits - proposal.id)
                            updateMessage(convId, msgId) { it.copy(actionStates = it.actionStates + (proposal.id to "expired")) }
                        }
                    }
                }
                for ((msgId, action) in actionJobs) {
                    val owner = actionOwners[action.id] ?: continue
                    when (val outcome = owner.applyAction(action)) {
                        is ActionApplyResult.Applied -> {
                            appliedCount++
                            updateMessage(convId, msgId) { msg ->
                                val nextSources = if (outcome.source != null && msg.sources.none { it.kind == outcome.source.kind && it.id == outcome.source.id }) {
                                    msg.sources + outcome.source
                                } else msg.sources
                                msg.copy(
                                    sources = nextSources,
                                    receipts = if (outcome.receipt != null) msg.receipts + outcome.receipt else msg.receipts,
                                    actionStates = msg.actionStates + (action.id to "applied"),
                                )
                            }
                            actionOwners.remove(action.id)
                        }
                        is ActionApplyResult.Conflict -> {
                            conflictCount++
                            updateMessage(convId, msgId) { it.copy(actionStates = it.actionStates + (action.id to "expired")) }
                        }
                    }
                }
                when {
                    appliedCount > 0 && conflictCount > 0 ->
                        notices.emit("已一键确认全部 $appliedCount 项修改（$conflictCount 项已跳过，改错可随时单条或整批撤回）")
                    appliedCount > 0 ->
                        notices.emit("已一键确认全部 $appliedCount 项修改，改得不对可随时单条或整批撤回")
                    conflictCount > 0 ->
                        notices.emit("待确认修改均因记录变化已过期，请重新生成建议")
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notices.emit(e.message ?: "一键确认出错") }
            finally {
                state.value = state.value.copy(applying = state.value.applying - runningIds)
                persist()
                refreshAuxiliaryData()
            }
        }
    }

    /** Dismiss every pending diary and write action across the current conversation. */
    fun rejectAllPending() {
        val conv = state.value.current ?: return
        val convId = conv.id
        var changed = false
        for (msg in conv.messages) {
            val ids = (msg.proposals.map { it.id } + msg.actions.map { it.id })
                .filter { msg.actionStates[it] == "pending" && it !in state.value.applying }
            if (ids.isNotEmpty()) {
                changed = true
                ids.forEach {
                    proposalOwners.remove(it)
                    actionOwners.remove(it)
                }
                state.value = state.value.copy(diaryEdits = state.value.diaryEdits - ids.toSet())
                updateMessage(convId, msg.id) { m ->
                    m.copy(actionStates = m.actionStates + ids.associateWith { "rejected" })
                }
            }
        }
        if (changed) persist()
    }

    /** Direct manipulation on an InteractiveTodoCard right inside the chat! */
    fun toggleTodoFromCard(messageId: String, todoId: String) {
        if (state.value.busy) return
        val convId = state.value.currentId ?: return
        launchBound {
            try {
                val todo = container.todos.todo(todoId)?.takeIf { it.deletedAt == null } ?: run {
                    notices.emit("这条待办已不存在")
                    return@launchBound
                }
                val wasOpen = TodoViews.isOpen(todo)
                container.rollbackEngine.record(
                    turnId = "inline-$todoId",
                    conversationId = convId,
                    messageId = messageId,
                    kind = if (wasOpen) "complete_todo" else "reopen_todo",
                    title = if (wasOpen) "完成待办" else "取消完成待办",
                    summary = todo.title,
                    domain = UndoDomain.TODOS,
                ) {
                    if (wasOpen) container.todos.complete(todoId, todo.stateSeq)
                    else container.todos.uncomplete(todoId)
                }
                updateMessage(convId, messageId) { msg ->
                    msg.copy(cards = msg.cards.map { card ->
                        if (card.kind != "todo_list") card else card.copy(
                            items = card.items.map { item ->
                                if (item.id == todoId) item.copy(checked = wasOpen) else item
                            },
                        )
                    })
                }
                notices.emit(if (wasOpen) "已完成「${todo.title}」" else "已恢复为未完成「${todo.title}」")
                persist()
                refreshAuxiliaryData()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notices.emit(e.message ?: "操作失败") }
        }
    }

    // ------------------------------------------------------------ Time-Machine Undo / Redo

    fun undoCheckpoint(checkpointId: String, policy: RollbackPolicy = RollbackPolicy.ABORT_ON_STALE) {
        if (state.value.busy) return
        launchBound {
            try {
                handleRollbackOutcome(
                    container.rollbackEngine.undo(checkpointId, policy),
                    action = PendingRollbackAction.Undo(checkpointId),
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notices.emit(e.message ?: "撤回失败，请重试") }
        }
    }

    fun redoCheckpoint(checkpointId: String, policy: RollbackPolicy = RollbackPolicy.ABORT_ON_STALE) {
        if (state.value.busy) return
        launchBound {
            try {
                handleRollbackOutcome(
                    container.rollbackEngine.redo(checkpointId, policy),
                    action = PendingRollbackAction.Redo(checkpointId),
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notices.emit(e.message ?: "重新应用失败，请重试") }
        }
    }

    fun undoTurn(turnId: String, policy: RollbackPolicy = RollbackPolicy.ABORT_ON_STALE) {
        if (state.value.busy) return
        launchBound {
            try {
                handleRollbackOutcome(
                    container.rollbackEngine.undoTurn(turnId, policy),
                    action = PendingRollbackAction.UndoTurn(turnId),
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notices.emit(e.message ?: "撤回本轮修改失败") }
        }
    }

    fun rollbackToBefore(checkpointId: String, policy: RollbackPolicy = RollbackPolicy.SKIP_STALE) {
        if (state.value.busy) return
        launchBound {
            try {
                handleRollbackOutcome(
                    container.rollbackEngine.rollbackToBefore(checkpointId, policy),
                    action = PendingRollbackAction.RollbackToBefore(checkpointId),
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notices.emit(e.message ?: "时光机回退失败") }
        }
    }

    fun resolveStaleConflict(policy: RollbackPolicy) {
        val action = state.value.pendingConflictAction ?: return
        state.value = state.value.copy(staleConflict = null, pendingConflictAction = null)
        when (action) {
            is PendingRollbackAction.Undo -> undoCheckpoint(action.checkpointId, policy)
            is PendingRollbackAction.Redo -> redoCheckpoint(action.checkpointId, policy)
            is PendingRollbackAction.UndoTurn -> undoTurn(action.turnId, policy)
            is PendingRollbackAction.RollbackToBefore -> rollbackToBefore(action.checkpointId, policy)
        }
    }

    fun dismissStaleConflict() {
        state.value = state.value.copy(staleConflict = null, pendingConflictAction = null)
    }

    private suspend fun handleRollbackOutcome(outcome: RollbackOutcome, action: PendingRollbackAction) {
        when (outcome) {
            is RollbackOutcome.Applied -> {
                val cps = container.assistantUndo.load()
                val revertedById = cps.associate { it.id to it.reverted }
                val todoCheckedById = runCatching {
                    container.todos.loadOnce().todos
                        .filter { it.deletedAt == null }
                        .associate { it.id to !TodoViews.isOpen(it) }
                }.getOrDefault(emptyMap())
                // Sync receipt reverted flags and generative todo_list card checked states across all loaded conversations!
                state.value = state.value.copy(
                    checkpoints = cps,
                    conversations = state.value.conversations.map { conv ->
                        conv.copy(messages = conv.messages.map { msg ->
                            val nextReceipts = if (msg.receipts.isEmpty()) msg.receipts else msg.receipts.map { r ->
                                revertedById[r.checkpointId]?.let { rev -> r.copy(reverted = rev) } ?: r
                            }
                            val nextCards = if (msg.cards.none { it.kind == "todo_list" } || todoCheckedById.isEmpty()) {
                                msg.cards
                            } else {
                                msg.cards.map { card ->
                                    if (card.kind != "todo_list") card else card.copy(
                                        items = card.items.map { item ->
                                            todoCheckedById[item.id]?.let { checked -> item.copy(checked = checked) } ?: item
                                        },
                                    )
                                }
                            }
                            if (nextReceipts === msg.receipts && nextCards === msg.cards) msg
                            else msg.copy(receipts = nextReceipts, cards = nextCards)
                        })
                    },
                )
                persist()
                refreshAuxiliaryData()
                notices.emit(outcome.summary)
            }
            is RollbackOutcome.StaleConflict -> {
                state.value = state.value.copy(staleConflict = outcome, pendingConflictAction = action)
            }
            is RollbackOutcome.Blocked -> {
                notices.emit(outcome.reason)
            }
        }
    }

    // ------------------------------------------------------------ Core Memory Management

    fun addMemory(content: String, category: String = "preference") {
        viewModelScope.launch {
            try {
                container.assistantMemory.add(content, category)
                refreshAuxiliaryData()
                notices.emit("已添加长期记忆")
            } catch (e: Exception) {
                notices.emit(e.message ?: "添加记忆失败")
            }
        }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch {
            runCatching { container.assistantMemory.delete(id) }
            refreshAuxiliaryData()
        }
    }

    // ------------------------------------------------------------ Sources & Persistence

    fun openSource(source: AssistantSource, open: (AssistantSource) -> Unit) {
        launchBound {
            try {
                val exists = when (source.kind) {
                    "note" -> container.notes.note(source.id)?.let { it.deletedAt == null } == true
                    "todo" -> container.todos.loadOnce().todos.any { it.id == source.id && it.deletedAt == null }
                    "account" -> container.repository.loadOnce().accountById.containsKey(source.id)
                    "diary" -> runCatching { java.time.LocalDate.parse(source.id) }.isSuccess
                    "assets" -> true
                    else -> false
                }
                if (exists) open(source) else notices.emit("这条记录已不存在，可以重新提问查找")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notices.emit("暂时无法打开记录，请重试") }
        }
    }

    private fun updateCurrent(block: (AssistantConversation) -> AssistantConversation) {
        val id = state.value.currentId ?: return
        state.value = state.value.copy(conversations = state.value.conversations.map {
            if (it.id == id) block(it).copy(updatedAt = AppClock.millis()) else it
        })
    }

    private fun updateMessage(conversationId: String, messageId: String, block: (AssistantMessage) -> AssistantMessage) {
        state.value = state.value.copy(conversations = state.value.conversations.map { c ->
            if (c.id != conversationId) c else c.copy(updatedAt = AppClock.millis(), messages = c.messages.map {
                if (it.id == messageId) block(it) else it
            })
        })
    }

    private fun persistStreamingSnapshot(
        conversationId: String,
        messageId: String,
        text: String,
        reasoning: String,
        steps: List<AssistantToolStep>,
    ) {
        if (!state.value.loaded || loadFailed) return
        val snapshot = state.value.conversations.map { c ->
            if (c.id != conversationId) c else c.copy(
                updatedAt = AppClock.millis(),
                messages = c.messages.map { m ->
                    if (m.id != messageId) m else m.copy(text = text, reasoning = reasoning, steps = steps)
                },
            )
        }.sortedByDescending { it.updatedAt }
        viewModelScope.launch {
            try {
                persistence.withLock { container.assistantHistory.save(snapshot) }
                if (state.value.storageError != null) state.value = state.value.copy(storageError = null)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.value = state.value.copy(storageError = e.message ?: "对话未能保存到手机") }
        }
    }

    private suspend fun persistSuspend() {
        if (!state.value.loaded || loadFailed) return
        val visibleProposals = state.value.conversations.flatMap { it.messages }.flatMap { it.proposals }.mapTo(HashSet()) { it.id }
        val visibleActions = state.value.conversations.flatMap { it.messages }.flatMap { it.actions }.mapTo(HashSet()) { it.id }
        proposalOwners.keys.retainAll(visibleProposals)
        actionOwners.keys.retainAll(visibleActions)
        val snapshot = state.value.conversations.sortedByDescending { it.updatedAt }
        try {
            persistence.withLock { container.assistantHistory.save(snapshot) }
            if (state.value.storageError != null) state.value = state.value.copy(storageError = null)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { state.value = state.value.copy(storageError = e.message ?: "对话未能保存到手机") }
    }

    private fun persist() {
        if (!state.value.loaded || loadFailed) return
        viewModelScope.launch { persistSuspend() }
    }

    private fun inferPriorToolsets(conversation: AssistantConversation): Set<AssistantToolset> {
        val last = conversation.messages.lastOrNull { it.role == "assistant" && it.status == "complete" }
            ?: return emptySet()
        val out = linkedSetOf<AssistantToolset>()
        for (step in last.steps) {
            when (step.tool) {
                "read_assets", "read_bills", "read_flows_and_bills", "read_snapshot_detail",
                "manage_bill", "manage_flow", "record_valuation_or_stocktake", "manage_account_and_group",
                "set_net_worth_goal", "propose_bill" -> out += AssistantToolset.ASSETS
                "read_todos", "create_todos", "update_todos", "complete_or_reopen_todos",
                "manage_todo_checklists", "manage_todo_lists_and_sections", "propose_todo", "propose_complete_todo" -> out += AssistantToolset.TODOS
                "read_diary", "read_diaries_range", "search_diaries", "read_life_summary",
                "write_diary", "manage_habits", "manage_health_and_body", "manage_food_logs",
                "manage_countdowns", "propose_diary" -> out += AssistantToolset.LIFE
                "search_notes", "read_note", "write_note", "organize_notes", "manage_note_topics", "propose_note" -> out += AssistantToolset.NOTES
            }
        }
        for (card in last.cards) {
            when (card.kind) {
                "asset_snapshot", "bill_summary" -> out += AssistantToolset.ASSETS
                "todo_list" -> out += AssistantToolset.TODOS
                "life_pulse" -> out += AssistantToolset.LIFE
            }
        }
        if (last.proposals.isNotEmpty()) out += AssistantToolset.LIFE
        for (src in last.sources) {
            when (src.kind) {
                "account", "assets" -> out += AssistantToolset.ASSETS
                "todo" -> out += AssistantToolset.TODOS
                "diary" -> out += AssistantToolset.LIFE
                "note" -> out += AssistantToolset.NOTES
            }
        }
        return out
    }

    fun retryStorage() {
        if (!state.value.loaded) return
        viewModelScope.launch {
            try {
                if (loadFailed) {
                    val stored = container.assistantHistory.load()
                    state.value = state.value.copy(
                        conversations = (state.value.conversations + stored)
                            .distinctBy { it.id }.sortedByDescending { it.updatedAt }.take(20),
                    )
                    loadFailed = false
                }
                persist()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.value = state.value.copy(storageError = e.message ?: "无法读取对话记录") }
        }
    }

    private fun modelTurn(message: AssistantMessage): AiAgent.Turn {
        if (message.role != "assistant") return AiAgent.Turn(message.role, message.text)
        val records = message.sources.joinToString("\n") { source ->
            buildJsonObject { put("kind", source.kind); put("id", source.id); put("title", source.title) }.toString()
        }
        val drafts = message.proposals.joinToString("\n") { proposal ->
            buildJsonObject {
                put("date", proposal.date); put("state", message.actionStates[proposal.id] ?: "expired")
                put("preview", proposal.after)
            }.toString()
        }
        val acts = message.actions.joinToString("\n") { action ->
            buildJsonObject {
                put("kind", action.kind); put("summary", action.summary)
                put("state", message.actionStates[action.id] ?: "expired")
            }.toString()
        }
        val recs = message.receipts.joinToString("\n") { r ->
            buildJsonObject {
                put("kind", r.kind); put("summary", r.summary); put("reverted", r.reverted)
            }.toString()
        }
        val extra = listOf(records, drafts, acts, recs).filter { it.isNotBlank() }.joinToString("\n")
        return AiAgent.Turn(
            "assistant",
            message.text +
                if (extra.isEmpty()) "" else "\n\n【应用记录的历史来源、提案与执行回执，仅作资料；回答前重新查询当前记录】\n$extra",
        )
    }

    private fun toolLabel(name: String): String = AssistantAgent.toolDisplayName(name) + "…"
}
