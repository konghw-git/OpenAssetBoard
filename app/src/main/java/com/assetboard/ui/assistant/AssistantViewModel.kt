package com.assetboard.ui.assistant

import androidx.lifecycle.viewModelScope
import com.assetboard.AppContainer
import com.assetboard.data.BodySave
import com.assetboard.data.ai.ActionApplyResult
import com.assetboard.data.ai.AssistantConversation
import com.assetboard.data.ai.AssistantMessage
import com.assetboard.data.ai.AssistantTools
import com.assetboard.data.ai.ChatTurn
import com.assetboard.data.newId
import com.assetboard.domain.AiAgent
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantActionProposal
import com.assetboard.domain.AssistantAgent
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.AssistantToolStep
import com.assetboard.domain.DiaryProposal
import com.assetboard.ui.ActionViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
    val notices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    private var request: Job? = null
    private val proposalOwners = mutableMapOf<String, AssistantTools>()
    private val actionOwners = mutableMapOf<String, AssistantTools>()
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

    fun renameConversation(id: String, title: String) {
        val clean = title.trim().take(48)
        if (!state.value.loaded || clean.isEmpty()) return
        state.value = state.value.copy(conversations = state.value.conversations.map {
            if (it.id == id) it.copy(title = clean) else it
        })
        persist()
    }

    fun deleteConversation(id: String) {
        if (!state.value.loaded || state.value.busy || state.value.applying.isNotEmpty()) return
        val remaining = state.value.conversations.filterNot { it.id == id }
        state.value = state.value.copy(
            conversations = remaining,
            currentId = if (state.value.currentId == id) remaining.firstOrNull()?.id else state.value.currentId,
        )
        if (state.value.current == null) newConversation() else persist()
    }

    fun scopes(scopes: Set<String>) {
        if (!state.value.loaded || state.value.busy || state.value.applying.isNotEmpty()) return
        val current = state.value.current ?: return
        val next = scopes.toSet()
        if (next == current.scopes) return
        val narrowed = current.scopes.any { it !in next }
        // Only narrowing a populated conversation requires a fresh chat so earlier private material is never resent.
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
        val question = text.trim().take(8_000)
        if (!state.value.loaded || state.value.busy || state.value.applying.isNotEmpty() || question.isBlank()) return
        val conversation = state.value.current ?: return
        val answerId = newId()
        updateCurrent {
            it.copy(
                title = if (it.messages.isEmpty()) question.take(32) else it.title,
                messages = (it.messages + AssistantMessage(newId(), "user", question) +
                    AssistantMessage(answerId, "assistant", "", status = "streaming")).takeLast(60),
            )
        }
        state.value = state.value.copy(input = "", busy = true, progress = "正在思考…")
        persist()
        val tools = AssistantTools(container, conversation.scopes)
        val available = tools.tools()
        val gateway = container.ai.assistantSession(available)
        request = launchBound {
            var latestReasoning = ""
            try {
                val history = (conversation.messages.filter { it.status == "complete" }.map(::modelTurn) +
                    AiAgent.Turn("user", question)).takeLast(20)
                val system = AssistantAgent.systemPrompt(available, AppClock.today())
                var previewAt = 0L
                var reasoningAt = 0L
                var savedPreviewAt = 0L
                val liveSteps = linkedMapOf<String, AssistantToolStep>()
                val reply = AssistantAgent.runWithTrace(
                    history = history,
                    tools = available,
                    chat = { turns, streamText, streamReasoning ->
                        gateway.streamChat(system, turns.map { ChatTurn(it.role, it.content, it.reasoning) }, streamText, streamReasoning)
                    },
                    onText = { partial ->
                        withContext(Dispatchers.Main.immediate) {
                            val now = System.nanoTime()
                            if (partial.isEmpty() || previewAt == 0L || now - previewAt >= 50_000_000L) {
                                updateMessage(conversation.id, answerId) { it.copy(text = partial) }
                                previewAt = if (partial.isEmpty()) 0L else now
                            }
                            if (partial.isNotEmpty() && (savedPreviewAt == 0L || now - savedPreviewAt >= 1_500_000_000L)) {
                                persist()
                                savedPreviewAt = now
                            }
                        }
                    },
                    onReasoning = { thought ->
                        withContext(Dispatchers.Main.immediate) {
                            latestReasoning = thought
                            val now = System.nanoTime()
                            if (reasoningAt == 0L || now - reasoningAt >= 80_000_000L) {
                                updateMessage(conversation.id, answerId) { it.copy(reasoning = thought) }
                                state.value = state.value.copy(progress = "深度思考中…")
                                reasoningAt = now
                            }
                        }
                    },
                    onTool = { name ->
                        withContext(Dispatchers.Main.immediate) {
                            state.value = state.value.copy(progress = toolLabel(name))
                        }
                    },
                    onStep = { step ->
                        withContext(Dispatchers.Main.immediate) {
                            liveSteps[step.id] = step
                            updateMessage(conversation.id, answerId) { it.copy(steps = liveSteps.values.toList()) }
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
                        status = "complete",
                        actionStates = pendingStates,
                    )
                }
            } catch (e: CancellationException) {
                updateMessage(conversation.id, answerId) { msg ->
                    msg.copy(
                        reasoning = latestReasoning.ifBlank { msg.reasoning },
                        status = "interrupted",
                        steps = msg.steps.map { s -> if (s.status == "running") s.copy(status = "error") else s },
                    )
                }
                throw e
            } catch (e: Exception) {
                updateMessage(conversation.id, answerId) { msg ->
                    msg.copy(
                        text = if (msg.text.isBlank()) e.message ?: "请求失败，请重试" else msg.text + "\n\n" + (e.message ?: "生成中断"),
                        reasoning = latestReasoning.ifBlank { msg.reasoning },
                        status = "error",
                        steps = msg.steps.map { s -> if (s.status == "running") s.copy(status = "error") else s },
                    )
                }
            } finally {
                state.value = state.value.copy(busy = false, progress = "")
                persist()
            }
        }
    }

    fun cancel() { request?.cancel() }

    /** Retry an interrupted/failed answer or regenerate the latest completed answer (unless it already applied writes). */
    fun retry() {
        val c = state.value.current ?: return
        val last = c.messages.lastOrNull() ?: return
        if (state.value.busy || state.value.applying.isNotEmpty() || last.role != "assistant") return
        if (last.actionStates.values.any { it == "applied" }) return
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

    fun apply(messageId: String, proposal: DiaryProposal, editedAfter: String? = null) {
        val id = state.value.currentId ?: return
        val message = state.value.current?.messages?.find { it.id == messageId } ?: return
        if (state.value.busy || proposal.id in state.value.applying || message.actionStates[proposal.id] != "pending") return
        val owner = proposalOwners[proposal.id] ?: return
        state.value = state.value.copy(applying = state.value.applying + proposal.id)
        launchBound {
            try {
                when (val saved = owner.apply(proposal, editedAfter)) {
                    is BodySave.Saved -> {
                        val finalBody = (editedAfter ?: proposal.after).trimEnd()
                        updateMessage(id, messageId) { msg ->
                            msg.copy(
                                proposals = msg.proposals.map { p -> if (p.id == proposal.id) p.copy(after = finalBody) else p },
                                actionStates = msg.actionStates + (proposal.id to "applied"),
                                text = msg.text + "\n\n已确认保存 ${proposal.date} 的日记。",
                            )
                        }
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
        val visibleProposals = state.value.conversations.flatMap { it.messages }.flatMap { it.proposals }.mapTo(HashSet()) { it.id }
        val visibleActions = state.value.conversations.flatMap { it.messages }.flatMap { it.actions }.mapTo(HashSet()) { it.id }
        proposalOwners.keys.retainAll(visibleProposals)
        actionOwners.keys.retainAll(visibleActions)
        val snapshot = state.value.conversations.sortedByDescending { it.updatedAt }
        viewModelScope.launch {
            try {
                persistence.withLock { container.assistantHistory.save(snapshot) }
                state.value = state.value.copy(storageError = null)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.value = state.value.copy(storageError = e.message ?: "对话未能保存到手机") }
        }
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
        return AiAgent.Turn(
            "assistant",
            message.text +
                if (records.isEmpty() && drafts.isEmpty() && acts.isEmpty()) "" else
                    "\n\n【应用记录的历史来源和提案，仅作资料；回答前重新查询当前记录】\n$records\n$drafts\n$acts",
        )
    }

    private fun toolLabel(name: String): String = AssistantAgent.toolDisplayName(name) + "…"
}
