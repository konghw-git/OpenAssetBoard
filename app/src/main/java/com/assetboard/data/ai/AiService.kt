package com.assetboard.data.ai

import com.assetboard.data.SettingsStore
import com.assetboard.domain.AiAgent
import com.assetboard.domain.AssistantAttachment
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** An in-memory request configuration. In particular, a probe can use an unsaved form draft. */
class AiEndpoint(val apiKey: String, val baseUrl: String, val model: String)

private const val PROBE_PROMPT = "只回复两个字：正常"
private const val PROBE_MESSAGE = "正常"

/** The chat endpoint behind the AI editor helpers; [AiService] talks to Bailian, tests to a fake. */
interface AiGateway {
    /** Pin a multi-round conversation to one provider, even if synced settings change mid-run. */
    fun session(): AiGateway = this
    /** Native tools when supported; simple gateways keep the existing text protocol. */
    fun assistantSession(tools: List<AiAgent.Tool>): AiGateway = session()
    /** Dynamic native toolset session (supports runtime `load_toolset` expansion). */
    fun assistantSession(toolsProvider: () -> List<AiAgent.Tool>): AiGateway = assistantSession(toolsProvider())
    /** The assistant's reply to one system+user exchange. Throws with a user-readable message. */
    suspend fun complete(system: String, user: String): String

    /**
     * The assistant's reply to a running conversation (user/assistant turns after the system).
     * The default folds the transcript into one [complete] call, which is all a plain chat
     * endpoint or a test fake needs; [AiService] sends the real message list.
     */
    suspend fun chat(system: String, history: List<ChatTurn>): String {
        val user = history.joinToString("\n\n") { turn ->
            if (turn.role == "assistant") "助手：${turn.content}" else turn.content
        }
        return complete(system, user)
    }

    /** Cumulative text as it arrives; the returned value is the complete reply. */
    suspend fun stream(system: String, user: String, onText: suspend (String) -> Unit): String =
        complete(system, user).also { onText(it) }

    suspend fun streamChat(system: String, history: List<ChatTurn>, onText: suspend (String) -> Unit): String =
        chat(system, history).also { onText(it) }

    /** Variant that also surfaces reasoning tokens from thinking models (DeepSeek-R1, QwQ, Qwen3, etc.). */
    suspend fun streamChat(
        system: String,
        history: List<ChatTurn>,
        onText: suspend (String) -> Unit,
        onReasoning: suspend (String) -> Unit,
    ): String = streamChat(system, history, onText)

    /** A tiny exchange to prove the key, URL and model work; returns the model's greeting. */
    suspend fun testConnection(endpoint: AiEndpoint, onText: suspend (String) -> Unit = {}): String =
        stream(PROBE_PROMPT, PROBE_MESSAGE, onText)

    /** Latest server-reported token usage observed on this session, if the provider exposed it. */
    fun lastTokenUsage(): TokenUsage? = null
}

/** Provider-reported token counts from an OpenAI-compatible `usage` payload. */
data class TokenUsage(
    val promptTokens: Int,
    val completionTokens: Int,
    val totalTokens: Int,
)

/** One message of an agent conversation; [role] is "user" or "assistant". */
data class ChatTurn(
    val role: String,
    val content: String,
    val reasoning: String? = null,
    val attachments: List<AssistantAttachment> = emptyList(),
)

@Serializable
private data class ChatChoice(
    val delta: ChatDelta? = null,
    val message: ChatDelta? = null,
    val finish_reason: String? = null,
)

@Serializable
private data class ChatDelta(
    val content: String? = null,
    val reasoning_content: String? = null,
    val reasoning: String? = null,
)

@Serializable
private data class ChatUsage(
    val prompt_tokens: Int? = null,
    val completion_tokens: Int? = null,
    val total_tokens: Int? = null,
)

@Serializable
private data class ChatResponse(
    val choices: List<ChatChoice> = emptyList(),
    val error: ApiErrorDetail? = null,
    val usage: ChatUsage? = null,
)

@Serializable
private data class ApiErrorBody(val error: ApiErrorDetail? = null)

@Serializable
private data class ApiErrorDetail(val message: String? = null)

/**
 * Chat completions against an OpenAI-compatible endpoint (Aliyun Bailian's compatible mode by
 * default). Supports streaming text, reasoning tokens, and multimodal image attachments.
 */
class AiService(private val settings: SettingsStore) : AiGateway {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    override fun session(): AiGateway {
        val endpoint = AiEndpoint(settings.aiApiKey.value, settings.aiBaseUrl.value, settings.aiModel.value)
        return fixedSession(endpoint)
    }

    override fun assistantSession(tools: List<AiAgent.Tool>): AiGateway =
        assistantSession { tools }

    override fun assistantSession(toolsProvider: () -> List<AiAgent.Tool>): AiGateway {
        val endpoint = AiEndpoint(settings.aiApiKey.value, settings.aiBaseUrl.value, settings.aiModel.value)
        return NativeAssistantGateway(endpoint, toolsProvider, client, { settings.networkEnabled.value }, fixedSession(endpoint))
    }

    private fun fixedSession(endpoint: AiEndpoint): AiGateway {
        return object : AiGateway {
            @Volatile private var usage: TokenUsage? = null
            override fun lastTokenUsage(): TokenUsage? = usage
            override suspend fun complete(system: String, user: String): String =
                request(endpoint, system, listOf(ChatTurn("user", user)), {}, {}, onUsage = { usage = it })
            override suspend fun streamChat(system: String, history: List<ChatTurn>, onText: suspend (String) -> Unit): String =
                request(endpoint, system, history, onText, {}, onUsage = { usage = it })
            override suspend fun streamChat(
                system: String,
                history: List<ChatTurn>,
                onText: suspend (String) -> Unit,
                onReasoning: suspend (String) -> Unit,
            ): String = request(endpoint, system, history, onText, onReasoning, onUsage = { usage = it })
        }
    }

    override suspend fun complete(system: String, user: String): String =
        chat(system, listOf(ChatTurn("user", user)))

    override suspend fun chat(system: String, history: List<ChatTurn>): String = streamChat(system, history) {}

    override suspend fun stream(system: String, user: String, onText: suspend (String) -> Unit): String =
        streamChat(system, listOf(ChatTurn("user", user)), onText)

    override suspend fun streamChat(
        system: String, history: List<ChatTurn>, onText: suspend (String) -> Unit,
    ): String = request(AiEndpoint(settings.aiApiKey.value, settings.aiBaseUrl.value, settings.aiModel.value), system, history, onText, {})

    override suspend fun streamChat(
        system: String, history: List<ChatTurn>, onText: suspend (String) -> Unit, onReasoning: suspend (String) -> Unit,
    ): String = request(AiEndpoint(settings.aiApiKey.value, settings.aiBaseUrl.value, settings.aiModel.value), system, history, onText, onReasoning)

    override suspend fun testConnection(endpoint: AiEndpoint, onText: suspend (String) -> Unit): String =
        request(endpoint, PROBE_PROMPT, listOf(ChatTurn("user", PROBE_MESSAGE)), onText, {})

    private suspend fun request(
        endpoint: AiEndpoint,
        system: String,
        history: List<ChatTurn>,
        onText: suspend (String) -> Unit,
        onReasoning: suspend (String) -> Unit,
        onUsage: (TokenUsage) -> Unit = {},
    ): String = withContext(Dispatchers.IO) {
        val key = endpoint.apiKey.trim()
        if (key.isEmpty()) throw AiException("未配置 API Key，请先填写", missingKey = true)
        if (!settings.networkEnabled.value) throw AiException("已关闭联网，请到设置里开启")
        val base = normalizeBaseUrl(endpoint.baseUrl)
        val payload = buildJsonObject {
            put("model", endpoint.model.trim().ifEmpty { SettingsStore.DEFAULT_AI_MODEL })
            put("stream", true)
            put("messages", JsonArray(buildList {
                add(buildJsonObject { put("role", "system"); put("content", system) })
                history.forEach { turn ->
                    add(buildJsonObject {
                        put("role", turn.role)
                        if (turn.role == "user" && turn.attachments.isNotEmpty()) {
                            put("content", encodeMultimodalContent(turn.content, turn.attachments))
                        } else {
                            put("content", turn.content)
                        }
                    })
                }
            }))
        }.toString()
        val call = client.newCall(Request.Builder()
            .url("$base/chat/completions")
            .header("Authorization", "Bearer $key")
            .header("Accept", "text/event-stream")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build())
        val disconnect = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
            try { awaitCancellation() } finally { call.cancel() }
        }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) throw apiError(response.code, response.body.string())
                val answer = StringBuilder()
                val reasoning = StringBuilder()
                var finished = false
                var done = false
                val isJson = response.header("Content-Type").orEmpty().contains("application/json", ignoreCase = true)
                response.body.charStream().buffered().use { reader ->
                    val event = StringBuilder()
                    suspend fun consume() {
                        val data = event.toString().trim()
                        event.setLength(0)
                        if (data.isEmpty()) return
                        if (data == "[DONE]") { done = true; return }
                        val reply = try { json.decodeFromString(ChatResponse.serializer(), data) }
                        catch (e: Exception) { throw AiException("AI 服务返回了无法识别的流式内容", e) }
                        reply.error?.let {
                            throw AiException(it.message ?: "AI 服务中断了输出")
                        }
                        reply.usage?.let { u ->
                            val pt = u.prompt_tokens ?: 0
                            val ct = u.completion_tokens ?: 0
                            val tt = u.total_tokens ?: (pt + ct)
                            if (pt > 0 || tt > 0) onUsage(TokenUsage(pt, ct, tt))
                        }
                        val choice = reply.choices.firstOrNull() ?: return
                        val thought = choice.delta?.reasoning_content ?: choice.delta?.reasoning
                            ?: choice.message?.reasoning_content ?: choice.message?.reasoning
                        if (!thought.isNullOrEmpty() && reasoning.length < 32_000) {
                            reasoning.append(thought)
                            onReasoning(reasoning.toString())
                        }
                        (choice.delta?.content ?: choice.message?.content)?.takeIf { it.isNotEmpty() }?.let {
                            answer.append(it)
                            onText(answer.toString())
                        }
                        if (choice.finish_reason != null) {
                            if (choice.finish_reason == "length") throw AiException("AI 输出达到长度限制，请缩短内容后重试")
                            if (choice.finish_reason == "content_filter") throw AiException("AI 服务未能完成这次输出")
                            finished = true
                        }
                    }
                    if (isJson) {
                        val buffer = CharArray(4_096)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = reader.read(buffer)
                            if (count < 0) break
                            event.append(buffer, 0, count)
                            if (event.length > 256_000) throw AiException("AI 返回内容过长，请缩短问题后重试")
                        }
                        consume()
                    } else {
                        while (!done) {
                            currentCoroutineContext().ensureActive()
                            val line = reader.readLine() ?: break
                            when {
                                line.isEmpty() -> consume()
                                line.startsWith("data:") -> {
                                    val payload = line.substring(5).removePrefix(" ")
                                    if (payload.trim() == "[DONE]") {
                                        if (event.isNotEmpty()) consume()
                                        if (!done) {
                                            event.append("[DONE]")
                                            consume()
                                        }
                                    } else {
                                        if (event.isNotEmpty() && isBalancedJson(event.toString())) {
                                            consume()
                                        }
                                        if (!done) {
                                            if (event.isNotEmpty()) event.append('\n')
                                            event.append(payload)
                                        }
                                    }
                                }
                                line.trimStart().startsWith("{") -> {
                                    if (event.isNotEmpty() && isBalancedJson(event.toString())) {
                                        consume()
                                    }
                                    if (!done && event.isEmpty()) {
                                        event.append(line)
                                    }
                                }
                            }
                        }
                        if (!done && event.isNotEmpty()) consume()
                    }
                }
                if (!done && !finished) throw AiException("AI 输出意外中断，请重试")
                answer.toString().trim('\r', '\n').takeIf { it.isNotEmpty() }
                    ?: throw AiException("AI 没有返回内容")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            throw AiException("网络连接失败，请检查网络", e)
        } finally {
            disconnect.cancelAndJoin()
            call.cancel()
        }
    }

    private fun apiError(status: Int, body: String): AiException {
        val detail = runCatching { json.decodeFromString(ApiErrorBody.serializer(), body).error?.message }
            .getOrNull()?.takeIf { it.isNotBlank() }
        return AiException(when (status) {
            401, 403 -> "API Key 无效或已过期"
            404 -> "接口地址或模型不存在，请检查设置"
            429 -> "请求太频繁或额度不足，请稍后再试"
            else -> detail ?: "AI 服务出错（HTTP $status）"
        })
    }

    companion object {
        private val BARE_V1_HOSTS = setOf(
            "https://api.deepseek.com",
            "https://api.openai.com",
            "https://api.siliconflow.cn",
            "https://api.moonshot.cn",
        )

        fun normalizeBaseUrl(raw: String): String {
            var base = raw.trim().trimEnd('/')
            if (base.isEmpty()) return SettingsStore.DEFAULT_AI_BASE_URL
            if (base.endsWith("/chat/completions")) {
                base = base.removeSuffix("/chat/completions").trimEnd('/')
            }
            if (base.lowercase() in BARE_V1_HOSTS) {
                base += "/v1"
            }
            return base
        }

        /** True when [raw] holds a complete, balanced JSON object/array (or `[DONE]`), for blank-line-less SSE proxies. */
        internal fun isBalancedJson(raw: String): Boolean {
            val s = raw.trim()
            if (s.isEmpty()) return false
            if (s == "[DONE]") return true
            val first = s[0]
            if (first != '{' && first != '[') return false
            var depth = 0
            var inString = false
            var escaped = false
            for (ch in s) {
                if (inString) {
                    if (escaped) escaped = false
                    else if (ch == '\\') escaped = true
                    else if (ch == '"') inString = false
                } else {
                    when (ch) {
                        '"' -> inString = true
                        '{', '[' -> depth++
                        '}', ']' -> {
                            depth--
                            if (depth < 0) return false
                        }
                    }
                }
            }
            return !inString && depth == 0
        }

        internal fun encodeMultimodalContent(text: String, attachments: List<AssistantAttachment>): JsonArray =
            JsonArray(buildList {
                add(buildJsonObject {
                    put("type", "text")
                    put("text", text)
                })
                attachments.forEach { att ->
                    if (att.dataUrl.isNotBlank()) {
                        add(buildJsonObject {
                            put("type", "image_url")
                            put("image_url", buildJsonObject {
                                put("url", att.dataUrl)
                            })
                        })
                    }
                }
            })
    }
}

/** A failure meant to be shown to the user as it is; [message] is already user-readable. */
class AiException(
    message: String,
    cause: Throwable? = null,
    val missingKey: Boolean = false,
) : Exception(message, cause)
