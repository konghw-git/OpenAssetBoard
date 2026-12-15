package com.assetboard.data.ai

import android.content.Context
import android.util.AtomicFile
import com.assetboard.data.newId
import com.assetboard.domain.AppClock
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
import kotlinx.serialization.json.Json

@Serializable
data class AssistantMemoryItem(
    val id: String,
    /** One of: "preference", "finance", "routine", "fact", "other". */
    val category: String = "preference",
    val content: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
private data class AssistantMemoryFile(
    val version: Int = 1,
    val items: List<AssistantMemoryItem> = emptyList(),
)

/**
 * Transparent, device-local Core Memory for the AI Agent.
 * Stored under `noBackupFilesDir/assistant-memory/<sha256(profileId)>.json` (separate from Room & sync)
 * so the user can inspect, edit, or delete every remembered preference at any time.
 */
class AssistantMemoryStore(context: Context, profileId: String) {
    private val file = memoryFile(context, profileId)
    private val atomicFile = AtomicFile(file)
    private val mutex = locks.getOrPut(file.absolutePath) { Mutex() }

    suspend fun load(): List<AssistantMemoryItem> = withContext(Dispatchers.IO) {
        mutex.withLock { readInternal() }
    }

    suspend fun add(content: String, category: String = "preference"): AssistantMemoryItem = withContext(Dispatchers.IO) {
        val clean = content.trim().take(MAX_ITEM_CHARS)
        require(clean.isNotEmpty()) { "记忆内容不能为空" }
        val normCat = normalizeCategory(category)
        mutex.withLock {
            val current = readInternal().toMutableList()
            val now = AppClock.millis()
            val existingIdx = current.indexOfFirst { it.content.equals(clean, ignoreCase = true) }
            val item = if (existingIdx >= 0) {
                current[existingIdx].copy(category = normCat, updatedAt = now).also { current[existingIdx] = it }
            } else {
                AssistantMemoryItem(newId(), normCat, clean, now, now).also {
                    current.add(0, it)
                }
            }
            writeInternal(current.sortedByDescending { it.updatedAt }.take(MAX_ITEMS))
            item
        }
    }

    suspend fun update(id: String, content: String, category: String? = null): AssistantMemoryItem? = withContext(Dispatchers.IO) {
        val clean = content.trim().take(MAX_ITEM_CHARS)
        require(clean.isNotEmpty()) { "记忆内容不能为空" }
        mutex.withLock {
            val current = readInternal().toMutableList()
            val idx = current.indexOfFirst { it.id == id }
            if (idx < 0) return@withLock null
            val prev = current[idx]
            val updated = prev.copy(
                content = clean,
                category = category?.let(::normalizeCategory) ?: prev.category,
                updatedAt = AppClock.millis(),
            )
            current[idx] = updated
            writeInternal(current.sortedByDescending { it.updatedAt }.take(MAX_ITEMS))
            updated
        }
    }

    suspend fun delete(id: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readInternal()
            val next = current.filterNot { it.id == id }
            if (next.size == current.size) return@withLock false
            writeInternal(next)
            true
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        mutex.withLock { writeInternal(emptyList()) }
    }

    suspend fun formatForPrompt(): String {
        val items = load()
        if (items.isEmpty()) return ""
        return items.take(30).joinToString("\n") { item ->
            "- [${categoryLabel(item.category)}] ${item.content}"
        }.take(2_400)
    }

    private fun readInternal(): List<AssistantMemoryItem> {
        val stream = try {
            atomicFile.openRead()
        } catch (_: FileNotFoundException) {
            return emptyList()
        }
        val bytes = stream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (output.size() + n > MAX_FILE_BYTES) return emptyList()
                output.write(buffer, 0, n)
            }
            output.toByteArray()
        }
        val parsed = runCatching {
            json.decodeFromString(AssistantMemoryFile.serializer(), bytes.toString(Charsets.UTF_8))
        }.getOrNull() ?: return emptyList()
        return parsed.items.take(MAX_ITEMS)
    }

    private fun writeInternal(items: List<AssistantMemoryItem>) {
        val bytes = json.encodeToString(AssistantMemoryFile.serializer(), AssistantMemoryFile(items = items))
            .toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_FILE_BYTES) throw IOException("长期记忆内容过大")
        val parent = file.parentFile!!
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("无法创建长期记忆目录")
        val stream = atomicFile.startWrite()
        try {
            stream.write(bytes)
            atomicFile.finishWrite(stream)
        } catch (e: IOException) {
            atomicFile.failWrite(stream)
            throw e
        }
    }

    companion object {
        const val MAX_ITEMS = 50
        const val MAX_ITEM_CHARS = 240
        private const val MAX_FILE_BYTES = 256 * 1024
        private val locks = ConcurrentHashMap<String, Mutex>()
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun normalizeCategory(raw: String): String = when (raw.trim().lowercase()) {
            "preference", "偏好" -> "preference"
            "finance", "财务", "资产" -> "finance"
            "routine", "习惯", "日程" -> "routine"
            "fact", "事实", "背景" -> "fact"
            else -> "other"
        }

        fun categoryLabel(category: String): String = when (category) {
            "preference" -> "偏好"
            "finance" -> "财务"
            "routine" -> "作息"
            "fact" -> "事实"
            else -> "其他"
        }

        internal fun memoryFile(context: Context, profileId: String): File {
            val digest = MessageDigest.getInstance("SHA-256").digest(profileId.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            return File(File(context.noBackupFilesDir, "assistant-memory"), "$digest.json")
        }
    }
}
