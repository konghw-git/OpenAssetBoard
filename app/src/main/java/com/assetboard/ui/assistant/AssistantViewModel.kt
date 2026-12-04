package com.assetboard.ui.assistant

import androidx.lifecycle.viewModelScope
import com.assetboard.AppContainer
import com.assetboard.data.BodySave
import com.assetboard.data.ai.AssistantConversation
import com.assetboard.data.ai.AssistantMessage
import com.assetboard.data.ai.AssistantTools
import com.assetboard.data.ai.ChatTurn
import com.assetboard.data.newId
import com.assetboard.domain.AiAgent
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantAgent
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.DiaryProposal
import com.assetboard.ui.ActionViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

val ASSISTANT_SCOPES = linkedMapOf("assets" to "资产", "todos" to "待办", "diary" to "日记", "notes" to "笔记")

data class AssistantState(
    val loaded: Boolean = false,
    val conversations: List<AssistantConversation> = emptyList(),
    val currentId: String? = null,
    val input: String = "",
    val busy: Boolean = false,
    val progress: String = "",
    val applying: Set<String> = emptySet(),
    val storageError: String? = null,
) {
    val current get() = conversations.firstOrNull { it.id == currentId }
}

class AssistantViewModel(private val container: AppContainer) : ActionViewModel(container) {
    val state = MutableStateFlow(AssistantState())
    val notices = MutableSharedFlow<String>(extraBufferCapacity = 4)
    private var request: Job? = null
    private val proposalOwners = mutableMapOf<String, AssistantTools>()
    private val persistence = Mutex()
    private var loadFailed = false

    init {
        viewModelScope.launch {
            try {
                val all = container.assistantHistory.load()
                state.value = state.value.copy(loaded = true, conversations = all, currentId = all.firstOrNull()?.id)
            } catch (e: Exception) {
                loadFailed = true
                state.value = state.value.copy(loaded = true, storageError = e.message ?: "无法读取对话记录")
            }
            if (state.value.current == null) newConversation()
        }
    }

    fun input(text: String) { state.value = state.value.copy(input = text.take(8_000)) }

    fun newConversation(scopes: Set<String> = state.value.current?.scopes ?: ASSISTANT_SCOPES.keys) {
        if (!state.value.loaded || state.value.busy || state.value.applying.isNotEmpty()) return
        val now = AppClock.millis()
        val conversation = AssistantConversation(newId(), "新对话", scopes = scopes.toSet(), createdAt = now, updatedAt = now)
        state.value = state.value.copy(conversations = (listOf(conversation) + state.value.conversations).take(20), currentId = conversation.id, input = "")
        persist()
    }

    fun select(id: String) {
        if (state.value.loaded && !state.value.busy && state.value.applying.isEmpty() && state.value.conversations.any { it.id == id }) {
            state.value = state.value.copy(currentId = id, input = "")
        }
    }

    fun deleteConversation(id: String) {
        if (!state.value.loaded || state.value.busy || state.value.applying.isNotEmpty()) return
        val remaining = state.value.conversations.filterNot { it.id == id }
        state.value = state.value.copy(conversations = remaining,
            currentId = if (state.value.currentId == id) remaining.firstOrNull()?.id else state.value.currentId)
        if (state.value.current == null) newConversation() else persist()
    }

    fun scopes(scopes: Set<String>) {
        if (!state.value.loaded || state.value.busy || state.value.applying.isNotEmpty()) return
        // A narrower data selection must not resend material from earlier messages.
        if (state.value.current?.messages?.isNotEmpty() == true) newConversation(scopes)
        else updateCurrent { it.copy(scopes = scopes.toSet()) }
        persist()
    }

    fun send(text: String = state.value.input) {
        val question = text.trim().take(8_000)
        if (!state.value.loaded || state.value.busy || state.value.applying.isNotEmpty() || question.isBlank()) return
        val conversation = state.value.current ?: return
        val answerId = newId()
        updateCurrent {
            it.copy(title = if (it.messages.isEmpty()) question.take(32) else it.title,
                messages = (it.messages + AssistantMessage(newId(), "user", question) +
                    AssistantMessage(answerId, "assistant", "", status = "streaming")).takeLast(60))
        }
        state.value = state.value.copy(input = "", busy = true, progress = "正在思考…")
        persist()
        val tools = AssistantTools(container, conversation.scopes)
        val available = tools.tools()
        val gateway = container.ai.assistantSession(available)
        request = launchBound {
            try {
                val history = (conversation.messages.filter { it.status == "complete" }.map(::modelTurn) +
                    AiAgent.Turn("user", question)).takeLast(20)
                val system = AssistantAgent.systemPrompt(available, AppClock.today())
                var previewAt = 0L
                var savedPreviewAt = 0L
                val reply = AssistantAgent.run(history, available,
                    chat = { turns, stream -> gateway.streamChat(system, turns.map { ChatTurn(it.role, it.content) }, stream) },
                    onText = { partial -> withContext(Dispatchers.Main.immediate) {
                        val now = System.nanoTime()
                        if (partial.isEmpty() || previewAt == 0L || now - previewAt >= 50_000_000L) {
                            updateMessage(conversation.id, answerId) { it.copy(text = partial) }
                            previewAt = if (partial.isEmpty()) 0L else now
                        }
                        if (partial.isNotEmpty() && (savedPreviewAt == 0L || now - savedPreviewAt >= 1_500_000_000L)) {
                            persist()
                            savedPreviewAt = now
                        }
                    } },
                    onTool = { name -> withContext(Dispatchers.Main.immediate) {
                        state.value = state.value.copy(progress = toolLabel(name))
                    } })
                tools.proposals.forEach { proposalOwners[it.id] = tools }
                updateMessage(conversation.id, answerId) {
                    it.copy(text = reply, sources = tools.sources, proposals = tools.proposals,
                        status = "complete", actionStates = tools.proposals.associate { p -> p.id to "pending" })
                }
            } catch (e: CancellationException) {
                updateMessage(conversation.id, answerId) { it.copy(status = "interrupted") }
                throw e
            } catch (e: Exception) {
                updateMessage(conversation.id, answerId) {
                    it.copy(text = if (it.text.isBlank()) e.message ?: "请求失败，请重试" else it.text + "\n\n" + (e.message ?: "生成中断"), status = "error")
                }
            } finally {
                state.value = state.value.copy(busy = false, progress = "")
                persist()
            }
        }
    }

    fun cancel() { request?.cancel() }

    fun retry() {
        val c = state.value.current ?: return
        if (state.value.busy || state.value.applying.isNotEmpty() || c.messages.lastOrNull()?.status !in setOf("error", "interrupted")) return
        val question = c.messages.getOrNull(c.messages.lastIndex - 1)?.takeIf { it.role == "user" }?.text ?: return
        updateCurrent { it.copy(messages = it.messages.dropLast(2)) }
        send(question)
    }

    fun reject(messageId: String, proposal: DiaryProposal) {
        val id = state.value.currentId ?: return
        if (proposal.id in state.value.applying) return
        proposalOwners.remove(proposal.id)
        updateMessage(id, messageId) { it.copy(actionStates = it.actionStates + (proposal.id to "rejected")) }
        persist()
    }

    fun apply(messageId: String, proposal: DiaryProposal) {
        val id = state.value.currentId ?: return
        val message = state.value.current?.messages?.find { it.id == messageId } ?: return
        if (state.value.busy || proposal.id in state.value.applying || message.actionStates[proposal.id] != "pending") return
        val owner = proposalOwners[proposal.id] ?: return
        state.value = state.value.copy(applying = state.value.applying + proposal.id)
        launchBound {
            try {
                when (val saved = owner.apply(proposal)) {
                    is BodySave.Saved -> {
                        updateMessage(id, messageId) { it.copy(actionStates = it.actionStates + (proposal.id to "applied"),
                            text = it.text + "\n\n已确认保存 ${proposal.date} 的日记。") }
                        proposalOwners.remove(proposal.id)
                        notices.emit(if (proposal.before.isEmpty()) "日记已保存" else "日记已更新，原文已保留在日记草稿中")
                    }
                    is BodySave.Conflict -> {
                        updateMessage(id, messageId) { it.copy(actionStates = it.actionStates + (proposal.id to "expired")) }
                        notices.emit(saved.reason + "，请重新生成修改建议")
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notices.emit(e.message ?: "保存失败，请重试") }
            finally {
                state.value = state.value.copy(applying = state.value.applying - proposal.id)
                persist()
            }
        }
    }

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

    private fun persist() {
        if (!state.value.loaded || loadFailed) return
        val visible = state.value.conversations.flatMap { it.messages }.flatMap { it.proposals }.mapTo(HashSet()) { it.id }
        proposalOwners.keys.retainAll(visible)
        val snapshot = state.value.conversations.sortedByDescending { it.updatedAt }
        viewModelScope.launch {
            try {
                persistence.withLock { container.assistantHistory.save(snapshot) }
                state.value = state.value.copy(storageError = null)
            }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.value = state.value.copy(storageError = e.message ?: "对话未能保存到手机") }
        }
    }

    fun retryStorage() {
        if (!state.value.loaded) return
        viewModelScope.launch {
            try {
                if (loadFailed) {
                    val stored = container.assistantHistory.load()
                    state.value = state.value.copy(conversations = (state.value.conversations + stored)
                        .distinctBy { it.id }.sortedByDescending { it.updatedAt }.take(20))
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
        return AiAgent.Turn("assistant", message.text +
            if (records.isEmpty() && drafts.isEmpty()) "" else
                "\n\n【应用记录的历史来源和候选正文，仅作资料；回答前重新查询当前记录】\n$records\n$drafts")
    }

    private fun toolLabel(name: String): String = when (name) {
        "read_assets" -> "正在核对资产数据…"
        "read_todos" -> "正在查看待办安排…"
        "read_diary", "search_diaries" -> "正在查阅日记…"
        "search_notes", "read_note" -> "正在查找笔记…"
        "propose_diary" -> "正在准备日记修改预览…"
        else -> "正在查阅所选资料…"
    }
}
