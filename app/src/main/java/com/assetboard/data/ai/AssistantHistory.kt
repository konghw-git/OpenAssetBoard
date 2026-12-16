package com.assetboard.data.ai

import android.content.Context
import android.util.AtomicFile
import com.assetboard.domain.AssistantActionProposal
import com.assetboard.domain.AssistantExecutionReceipt
import com.assetboard.domain.AssistantGenerativeCard
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.AssistantToolStep
import com.assetboard.domain.DiaryProposal
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Serializable
data class AssistantMessage(
    val id: String,
    val role: String,
    val text: String,
    val reasoning: String = "",
    val steps: List<AssistantToolStep> = emptyList(),
    val sources: List<AssistantSource> = emptyList(),
    val proposals: List<DiaryProposal> = emptyList(),
    val actions: List<AssistantActionProposal> = emptyList(),
    val status: String = "complete",
    val actionStates: Map<String, String> = emptyMap(),
    val receipts: List<AssistantExecutionReceipt> = emptyList(),
    val cards: List<AssistantGenerativeCard> = emptyList(),
    val turnId: String? = null,
    val attachmentLabels: List<String> = emptyList(),
    val createdAt: Long = 0L,
)

@Serializable
data class AssistantConversation(
    val id: String,
    val title: String,
    val messages: List<AssistantMessage> = emptyList(),
    val scopes: Set<String> = setOf("assets", "todos", "diary", "notes"),
    val createdAt: Long,
    val updatedAt: Long,
    val lastPromptTokens: Int? = null,
    val lastCompletionTokens: Int? = null,
    val lastUsageMessageCount: Int = 0,
    val archivedAt: Long? = null,
) {
    val isArchived: Boolean get() = archivedAt != null
}

@Serializable
private data class AssistantHistoryFile(
    val version: Int = 1,
    val conversations: List<AssistantConversation>,
)

/** Device-local history, separate from Room, sync and both app and Android backups. */
class AssistantHistoryStore(context: Context, profileId: String) {
    private val file = historyFile(context, profileId)
    private val atomicFile = AtomicFile(file)
    // Profile switches can briefly leave two containers alive. AtomicFile itself does not lock.
    private val mutex = locks.getOrPut(file.absolutePath) { Mutex() }

    suspend fun load(): List<AssistantConversation> = withContext(Dispatchers.IO) {
        mutex.withLock {
            retain(read()).map { conversation ->
                conversation.copy(messages = conversation.messages.map { message ->
                    val states = message.actionStates.mapValues { (_, state) ->
                        if (state == "pending") "expired" else state
                    }.toMutableMap()
                    // A previous process cannot authorize changes against today's records.
                    message.proposals.forEach { proposal -> states.putIfAbsent(proposal.id, "expired") }
                    message.actions.forEach { action -> states.putIfAbsent(action.id, "expired") }
                    message.copy(
                        status = if (message.status == "streaming") "interrupted" else message.status,
                        steps = message.steps.map { step ->
                            if (step.status == "running") step.copy(status = "error") else step
                        },
                        actionStates = states,
                    )
                })
            }
        }
    }

    suspend fun save(conversations: List<AssistantConversation>): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            // Do not overwrite unreadable history after a failed load, even from a new store.
            read()
            val kept = retain(conversations)
            validate(kept)
            val bytes = json.encodeToString(AssistantHistoryFile.serializer(), AssistantHistoryFile(conversations = kept))
                .toByteArray(Charsets.UTF_8)
            if (bytes.size > MAX_FILE_BYTES) throw IOException("AI 对话记录过大，请减少长消息或删除部分会话后重试；原记录已保留。")
            val parent = file.parentFile!!
            if (!parent.isDirectory && !parent.mkdirs()) throw IOException("无法创建 AI 对话记录目录，请检查设备存储空间。")
            val stream = try {
                atomicFile.startWrite()
            } catch (e: IOException) {
                throw IOException("无法保存 AI 对话记录，请检查设备存储空间后重试。", e)
            }
            try {
                stream.write(bytes)
                atomicFile.finishWrite(stream)
            } catch (e: IOException) {
                atomicFile.failWrite(stream)
                throw IOException("AI 对话记录保存失败，原记录已保留，请检查设备存储空间后重试。", e)
            }
        }
    }

    private fun read(): List<AssistantConversation> {
        val stream = try {
            atomicFile.openRead()
        } catch (e: FileNotFoundException) {
            if (!file.exists() && !File(file.path + ".bak").exists()) return emptyList()
            throw IOException("无法读取 AI 对话记录，原文件已保留，请重试。", e)
        }
        val bytes = stream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            try {
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > MAX_FILE_BYTES) throw IOException("AI 对话记录文件过大，未加载或覆盖原文件。")
                    output.write(buffer, 0, count)
                }
            } catch (e: IOException) {
                throw IOException("无法读取 AI 对话记录，原文件已保留。${e.message.orEmpty()}", e)
            }
            output.toByteArray()
        }
        val stored = try {
            json.decodeFromString(AssistantHistoryFile.serializer(), bytes.toString(Charsets.UTF_8))
        } catch (e: SerializationException) {
            throw IOException("AI 对话记录已损坏，原文件已保留，未覆盖或清空记录。", e)
        } catch (e: IllegalArgumentException) {
            throw IOException("AI 对话记录格式无法读取，原文件已保留。", e)
        }
        if (stored.version != 1) throw IOException("此 AI 对话记录版本暂不支持，请升级应用；原文件已保留。")
        validate(stored.conversations)
        return stored.conversations
    }

    private fun retain(conversations: List<AssistantConversation>): List<AssistantConversation> {
        val active = conversations
            .filter { !it.isArchived }
            .sortedByDescending { it.updatedAt }
            .take(MAX_CONVERSATIONS)
        val archived = conversations
            .filter { it.isArchived }
            .sortedByDescending { it.archivedAt ?: it.updatedAt }
            .take(MAX_ARCHIVED_CONVERSATIONS)
        return (active + archived).map { it.copy(messages = it.messages.takeLast(MAX_MESSAGES)) }
    }

    private fun validate(conversations: List<AssistantConversation>) {
        if (conversations.any { it.id.isBlank() } || conversations.map { it.id }.distinct().size != conversations.size ||
            conversations.any { conversation ->
                conversation.messages.any { it.id.isBlank() } ||
                    conversation.messages.map { it.id }.distinct().size != conversation.messages.size
            }
        ) throw IOException("AI 对话记录存在重复或无效标识，原文件已保留。")
    }

    companion object {
        internal const val MAX_CONVERSATIONS = 20
        internal const val MAX_ARCHIVED_CONVERSATIONS = 30
        internal const val MAX_MESSAGES = 60
        internal const val MAX_FILE_BYTES = 4 * 1024 * 1024
        private val locks = ConcurrentHashMap<String, Mutex>()
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        internal fun historyFile(context: Context, profileId: String): File {
            val digest = MessageDigest.getInstance("SHA-256").digest(profileId.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            return File(File(context.noBackupFilesDir, "assistant-history"), "$digest.json")
        }
    }
}
